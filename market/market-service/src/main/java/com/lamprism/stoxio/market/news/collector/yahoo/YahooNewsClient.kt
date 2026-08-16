package com.lamprism.stoxio.market.news.collector.yahoo

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.net.URLEncoder
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import org.springframework.stereotype.Service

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
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Fetches the headline RSS feed for [symbol] as a parsed XML [Document], or null when the request
     * fails or the body is not parseable.
     */
    fun headlineFeed(symbol: String, context: SourceRequestContext? = null): Document? {
        val uri = URI("$FEED_URL?s=${encode(symbol)}&region=US&lang=en-US")
        val xml = runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri = uri, context = context),
            ).requireResponse().bodyAsString()
        }.getOrNull() ?: return null
        return runCatching { Jsoup.parse(xml, FEED_URL, Parser.xmlParser()) }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val FEED_URL = "https://feeds.finance.yahoo.com/rss/2.0/headline"
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
