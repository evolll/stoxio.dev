package com.lamprism.stoxio.market.news.collector.xinhua

import java.net.URI
import org.jsoup.Jsoup
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * HTTP client for news.cn (Xinhua News Agency).
 *
 * Scrapes channel index pages for article links. Article body extraction is handled by the shared
 * news pipeline.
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

}
