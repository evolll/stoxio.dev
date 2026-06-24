package com.lamprism.stoxio.market.news.collector.gdelt

import com.lamprism.stoxio.market.collector.RateLimiter
import com.lamprism.stoxio.market.news.collector.eastmoney.ArticleMarkdownRenderer
import java.net.URI
import java.net.URLEncoder
import org.jsoup.Jsoup
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for the GDELT DOC 2.0 article-search API (api.gdeltproject.org).
 *
 * GDELT indexes global news in 65+ languages with no API key. The DOC endpoint in ArtList mode
 * returns matching articles as JSON. GDELT rate-limits aggressively (HTTP 429 with "limit requests
 * to one every 5 seconds"), so a per-client throttle keeps the cadence under that ceiling.
 *
 * Search queries are scoped to English and Chinese via `sourcelang` filters. Article body content is
 * fetched from the linked page on demand, with a separate throttle to avoid hammering arbitrary news
 * hosts.
 *
 * @author RollW
 */
@Service
class GdeltClient(
    private val restClient: RestClient,
) {

    // GDELT explicitly asks for no more than one request every 5 seconds per IP; the throttle plus
    // jitter keeps every query well under that ceiling.
    private val rateLimiter = RateLimiter.ofInterval(SEARCH_INTERVAL_MS, SEARCH_JITTER_MS)

    private val contentRateLimiter = RateLimiter.ofInterval(CONTENT_INTERVAL_MS, CONTENT_JITTER_MS)

    /**
     * Searches GDELT for [query] over the recent window, filtered to English + Chinese, returning
     * the raw JSON body, or null when the request fails.
     */
    fun searchArticles(query: String): String? {
        val uri = URI(
            "$DOC_URL?query=${encode("$query $LANGUAGE_FILTER")}" +
                    "&mode=ArtList&format=json&maxrecords=$MAX_RECORDS&timespan=$TIMESPAN&sort=DateDesc",
        )
        return rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }
    }

    /**
     * Fetches the article at [url] and renders its readable body as Markdown, or null when the page
     * cannot be read or no article container is found. Generic selectors cover the broad range of
     * news sites GDELT indexes; the surviving subtree is rendered through [ArticleMarkdownRenderer].
     */
    fun fetchArticleContent(url: String): String? {
        if (url.isEmpty()) {
            return null
        }
        val html = contentRateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(URI(url))
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        } ?: return null
        return extractContent(html, url)
    }

    private fun extractContent(html: String, baseUri: String): String? {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull() ?: return null
        for (selector in CONTENT_SELECTORS) {
            val body = document.selectFirst(selector) ?: continue
            body.select(NOISE_SELECTOR).forEach { node -> node.remove() }
            val markdown = ArticleMarkdownRenderer.render(body)
            if (markdown.length > MIN_CONTENT_LENGTH) {
                return markdown
            }
        }
        return null
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val DOC_URL = "https://api.gdeltproject.org/api/v2/doc/doc"
        private const val MAX_RECORDS = 75
        private const val TIMESPAN = "1d"
        private const val SEARCH_INTERVAL_MS = 5_000L
        private const val SEARCH_JITTER_MS = 500L
        private const val CONTENT_INTERVAL_MS = 1_000L
        private const val CONTENT_JITTER_MS = 300L
        private const val MIN_CONTENT_LENGTH = 80

        private const val LANGUAGE_FILTER = "(sourcelang:english OR sourcelang:chinese)"

        private val CONTENT_SELECTORS = listOf(
            "article",
            "main",
            "#article-body",
            ".article-body",
            ".article__body",
            ".story-body",
            ".post-content",
            "#content",
        )

        private const val NOISE_SELECTOR =
            "script, style, nav, header, footer, aside, form, figure, " +
                    ".ad, .advertisement, .newsletter, .related, .share, .social, .subscribe"
    }
}
