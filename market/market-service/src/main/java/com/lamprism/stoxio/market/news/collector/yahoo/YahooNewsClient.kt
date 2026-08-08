package com.lamprism.stoxio.market.news.collector.yahoo

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.net.URI
import java.net.URLEncoder
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * REST client for the Yahoo Finance per-ticker headline RSS feed (feeds.finance.yahoo.com).
 *
 * The headline feed returns the latest news for a single ticker as an RSS XML document, keyless. Each
 * item carries a real `<description>` body, so unlike Google News there is usually no need for a
 * follow-up article fetch.
 *
 * @author RollW
 */
@Service
class YahooNewsClient(
    private val httpClient: ExternalHttpClient,
) {

    /**
     * Fetches the headline RSS feed for [symbol] as a parsed XML [Document], or null when the request
     * fails or the body is not parseable.
     */
    fun headlineFeed(symbol: String, context: SourceRequestContext? = null): Document? {
        val uri = URI("$FEED_URL?s=${encode(symbol)}&region=US&lang=en-US")
        val xml = runCatching {
            httpClient.get(context)
                .uri(uri)
                .retrieve()
                .body<String>()
        }.getOrNull() ?: return null
        return runCatching { Jsoup.parse(xml, FEED_URL, Parser.xmlParser()) }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val FEED_URL = "https://feeds.finance.yahoo.com/rss/2.0/headline"
    }
}
