package com.lamprism.stoxio.market.news.collector.people

import java.net.URI
import org.jsoup.Jsoup
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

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
    fun parseChannelLinks(html: String, baseUri: String): List<Pair<String, String>> {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull() ?: return emptyList()
        return document.select("a[href]")
            .filter { link -> link.text().trim().length > 4 }
            .map { link -> link.attr("abs:href") to link.text().trim() }
            .filter { (url, _) -> url.endsWith(".html") || url.endsWith(".htm") }
            .distinctBy { it.first }
    }

}
