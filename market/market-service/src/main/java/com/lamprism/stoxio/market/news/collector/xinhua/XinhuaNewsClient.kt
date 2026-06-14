package com.lamprism.stoxio.market.news.collector.xinhua

import java.net.URI
import org.jsoup.Jsoup
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * HTTP client for news.cn (Xinhua News Agency).
 *
 * Scrapes channel index.htm pages for article links and fetches individual article bodies from
 * the #detailContent container.
 *
 * @author RollW
 */
@Service
class XinhuaNewsClient(
    private val restClient: RestClient,
) {

    fun fetchChannelPage(channelUrl: String): String? =
        runCatching {
            restClient.get()
                .uri(URI(channelUrl))
                .retrieve()
                .body(String::class.java)
        }.getOrNull()

    fun fetchArticleContent(url: String): String? {
        if (url.isEmpty()) {
            return null
        }
        val html = runCatching {
            restClient.get()
                .uri(URI(url))
                .retrieve()
                .body(String::class.java)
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

    /**
     * Parses a channel listing page and returns all article links (absolute URL + title pairs).
     */
    fun parseChannelLinks(html: String, baseUrl: String): List<Pair<String, String>> {
        val document = runCatching { Jsoup.parse(html, baseUrl) }.getOrNull() ?: return emptyList()
        return document.select("a[href]")
            .filter { link -> link.text().trim().length > 4 }
            .map { link ->
                val href = link.attr("href")
                val absoluteUrl = when {
                    href.startsWith("http") -> href
                    href.startsWith("//") -> "https:$href"
                    else -> "https://www.news.cn$href"
                }
                absoluteUrl to link.text().trim()
            }
            .filter { (url, _) -> url.endsWith(".html") || url.endsWith(".htm") }
            .distinctBy { it.first }
    }

    companion object {

        private val CONTENT_SELECTORS = listOf(
            "#detailContent",
            "#detail",
            ".article-body",
            "article",
        )

        private const val NOISE_SELECTOR =
            "script, style, .articleEdit, .editor, #articleEdit, .share"

        private const val MIN_CONTENT_LENGTH = 20
    }
}
