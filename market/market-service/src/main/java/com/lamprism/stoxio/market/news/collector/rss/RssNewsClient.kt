package com.lamprism.stoxio.market.news.collector.rss

import com.lamprism.stoxio.market.collector.RateLimiter
import com.lamprism.stoxio.market.news.collector.eastmoney.ArticleMarkdownRenderer
import java.net.URI
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/**
 * REST client for plain RSS/Atom feeds served by the major financial outlets (CNBC, MarketWatch,
 * Nasdaq).
 *
 * Every feed is a standard XML document parsed with jsoup's XML parser, the same approach used by
 * [com.lamprism.stoxio.market.news.collector.googlenews.GoogleNewsClient]. These hosts block on
 * request rate, so a shared per-client throttle paces every feed fetch; the feeds are keyless and
 * the global browser fingerprint from MarketHttpConfiguration is enough to be served.
 *
 * @author RollW
 */
@Service
class RssNewsClient(
    private val restClient: RestClient,
) {

    // One throttle shared across all RSS hosts: the scheduled run fetches a handful of feeds back to
    // back, and pacing them avoids tripping any single outlet's rate guard.
    private val rateLimiter = RateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the feed at [feedUrl] as a parsed XML [Document], or null when the request fails or the
     * body is not parseable.
     */
    fun fetchFeed(feedUrl: String): Document? {
        val xml = rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(URI(feedUrl))
                    .retrieve()
                    .body<String>()
            }.getOrNull()
        } ?: return null
        return runCatching { Jsoup.parse(xml, feedUrl, Parser.xmlParser()) }.getOrNull()
    }

    /**
     * Fetches the linked article at [url] and renders its readable body as Markdown, or null when the
     * page cannot be read or no article container is found. RSS `<description>` carries only a short
     * snippet, so the body is fetched from the article page like the other collectors do; the fetch is
     * throttled through the same [rateLimiter] as the feed fetches.
     *
     * Selectors are generic (the linked outlets are arbitrary third-party sites, not one known
     * publisher) and the surviving subtree is rendered through [ArticleMarkdownRenderer] so the stored
     * body reads as clean Markdown, the same shape EastMoney produces.
     */
    fun fetchArticleContent(url: String): String? {
        if (url.isEmpty()) {
            return null
        }
        val html = rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(URI(url))
                    .retrieve()
                    .body<String>()
            }.getOrNull()
        } ?: return null
        return extractContent(html, url)
    }

    private fun extractContent(html: String, baseUri: String): String? {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull() ?: return null
        for (selector in CONTENT_SELECTORS) {
            val body = document.selectFirst(selector) ?: continue
            body.select(NOISE_SELECTOR).forEach { node ->
                node.remove()
            }
            val markdown = ArticleMarkdownRenderer.render(body)
            if (markdown.length > MIN_CONTENT_LENGTH) {
                return markdown
            }
        }
        return null
    }

    companion object {
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
        private const val MIN_CONTENT_LENGTH = 80

        /**
         * Generic article-container selectors tried in order; the first whose rendered body clears the
         * minimum length wins. These mirror [com.lamprism.stoxio.market.news.collector.googlenews.GoogleNewsClient]
         * since the linked outlets are arbitrary third-party sites rather than one known publisher.
         */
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
