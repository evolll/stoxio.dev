package com.lamprism.stoxio.market.news.collector.people

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import org.jsoup.Jsoup
import org.springframework.stereotype.Service

/**
 * HTTP client for people.com.cn (People's Daily Online).
 *
 * Scrapes channel listing pages for article links. Article body extraction is handled by the shared
 * news pipeline.
 *
 * @author RollW
 */
@Service
class PeopleNewsClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun fetchChannelPage(channelUrl: String, context: SourceRequestContext? = null): String? =
        rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
                    .uri(URI(channelUrl))
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }

    /**
     * Parses a channel listing page and returns all article links (absolute URL + title pairs).
     */
    fun parseChannelLinks(html: String, baseUri: String): List<Pair<String, String>> {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull() ?: return emptyList()
        return document.select("a[href]")
            .filter { link -> link.text().trim().length > 4 }
            .map { link -> link.attr("abs:href") to link.text().trim() }
            .filter { (url, _) -> url.endsWith(".html") || url.endsWith(".htm") }
            .distinctBy { it.first }
    }

    companion object {
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
