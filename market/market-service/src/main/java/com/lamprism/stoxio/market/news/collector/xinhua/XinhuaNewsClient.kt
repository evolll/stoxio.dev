package com.lamprism.stoxio.market.news.collector.xinhua

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.jsoup.Jsoup
import org.springframework.stereotype.Service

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
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun fetchChannelPage(channelUrl: String, context: SourceRequestContext? = null): String? =
        runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri = URI(channelUrl), context = context),
            ).requireResponse().bodyAsString()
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

    companion object {
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
