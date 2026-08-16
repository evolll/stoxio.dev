package com.lamprism.stoxio.market.news.collector.rss

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import org.springframework.stereotype.Service

/**
 * REST client for plain RSS/Atom feeds served by the major financial outlets (CNBC, MarketWatch,
 * Nasdaq).
 *
 * Every feed is a standard XML document parsed with jsoup's XML parser. These hosts block on request
 * rate, so the unified host rate-limit policy paces every feed fetch; the feeds are keyless and the
 * global browser fingerprint is enough to be served.
 *
 * @author RollW
 */
@Service
class RssNewsClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Fetches the feed at [feedUrl] as a parsed XML [Document], or null when the request fails or the
     * body is not parseable.
     */
    fun fetchFeed(feedUrl: String, context: SourceRequestContext? = null): Document? {
        val xml = runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri = URI(feedUrl), context = context),
            ).requireResponse().bodyAsString()
        }.getOrNull() ?: return null
        return runCatching { Jsoup.parse(xml, feedUrl, Parser.xmlParser()) }.getOrNull()
    }

    companion object {
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
