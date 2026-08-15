package com.lamprism.stoxio.market.news.collector.googlenews

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.net.URLEncoder
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import org.springframework.stereotype.Service

/**
 * REST client for the Google News RSS search feed (news.google.com).
 *
 * Google News exposes a keyless RSS endpoint that returns the latest matching headlines as an XML
 * feed. Querying by free text covers both per-instrument news and broad topics, and a
 * `site:` qualifier folds in outlets the platform does not scrape directly such as Bloomberg and
 * Reuters. The feed carries only headline, link and a short description; full article extraction is
 * handled by the shared news pipeline.
 *
 * @author RollW
 */
@Service
class GoogleNewsClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the RSS feed for [query] as a parsed XML [Document], or null when the request fails or
     * the body is not parseable.
     *
     * @param query the free-text search query, used verbatim (callers add any `site:` qualifiers)
     */
    fun searchFeed(query: String, context: SourceRequestContext? = null): Document? {
        val uri = URI(
            "$SEARCH_URL?q=${encode(query)}" +
                    "&hl=$LANG&gl=$COUNTRY&ceid=$COUNTRY:${LANG.substringBefore('-')}",
        )
        val xml = rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
                    .uri(uri)
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        } ?: return null
        return runCatching { Jsoup.parse(xml, SEARCH_URL, Parser.xmlParser()) }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val SEARCH_URL = "https://news.google.com/rss/search"
        private const val LANG = "en-US"
        private const val COUNTRY = "US"
        private const val MIN_REQUEST_INTERVAL_MS = 2_000L
        private const val REQUEST_JITTER_MS = 500L
    }
}
