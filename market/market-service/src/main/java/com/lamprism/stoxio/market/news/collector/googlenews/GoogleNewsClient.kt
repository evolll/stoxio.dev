package com.lamprism.stoxio.market.news.collector.googlenews

import java.net.URI
import java.net.URLEncoder
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/**
 * REST client for the Google News RSS search feed (news.google.com).
 *
 * Google News exposes a keyless RSS endpoint that returns the latest matching headlines as an XML
 * feed. Querying by free text covers both per-symbol news (the company name) and broad topics, and a
 * `site:` qualifier folds in outlets the platform does not scrape directly such as Bloomberg and
 * Reuters. The feed carries only headline, link and a short description; the full article body, when
 * wanted, is fetched separately from the linked page.
 *
 * @author RollW
 */
@Service
class GoogleNewsClient(
    private val restClient: RestClient,
) {

    /**
     * Fetches the RSS feed for [query] as a parsed XML [Document], or null when the request fails or
     * the body is not parseable.
     *
     * @param query the free-text search query, used verbatim (callers add any `site:` qualifiers)
     */
    fun searchFeed(query: String): Document? {
        val uri = URI(
            "$SEARCH_URL?q=${encode(query)}" +
                    "&hl=$LANG&gl=$COUNTRY&ceid=$COUNTRY:${LANG.substringBefore('-')}",
        )
        val xml = runCatching {
            restClient.get()
                .uri(uri)
                .retrieve()
                .body(String::class.java)
        }.getOrNull() ?: return null
        return runCatching { Jsoup.parse(xml, SEARCH_URL, Parser.xmlParser()) }.getOrNull()
    }

    /**
     * Fetches and extracts the readable article body from [url], returning plain text, or null when
     * the page cannot be read or no article container is found. Selectors are generic because the
     * linked outlets are arbitrary third-party sites rather than one known publisher.
     */
    fun fetchArticleContent(url: String): String? {
        if (url.isEmpty()) {
            return null
        }
        val html = runCatching {
            restClient.get()
                .uri(URI(url))
                .retrieve()
                .body<String>()
        }.getOrNull() ?: return null
        return extractContent(html, url)
    }

    private fun extractContent(html: String, baseUri: String): String? {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull() ?: return null
        for (selector in CONTENT_SELECTORS) {
            val body = document.selectFirst(selector) ?: continue
            body.select(NOISE_SELECTOR).forEach { it.remove() }
            val text = body.text().trim()
            if (text.length > MIN_CONTENT_LENGTH) {
                return text
            }
        }
        return null
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val SEARCH_URL = "https://news.google.com/rss/search"
        private const val LANG = "en-US"
        private const val COUNTRY = "US"
        private const val MIN_CONTENT_LENGTH = 80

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
