package com.lamprism.stoxio.market.news.collector.rss

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * REST client for plain RSS/Atom feeds served by the major financial outlets (CNBC, MarketWatch,
 * Nasdaq).
 *
 * Every feed is a standard XML document parsed with jsoup's XML parser. These hosts block on request
 * rate, so a shared per-client throttle paces every feed fetch; the feeds are keyless and the global
 * browser fingerprint from MarketHttpConfiguration is enough to be served.
 *
 * @author RollW
 */
@Service
class RssNewsClient(
    private val httpClient: ExternalHttpClient,
) {

    // One throttle shared across all RSS hosts: the scheduled run fetches a handful of feeds back to
    // back, and pacing them avoids tripping any single outlet's rate guard.
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the feed at [feedUrl] as a parsed XML [Document], or null when the request fails or the
     * body is not parseable.
     */
    fun fetchFeed(feedUrl: String, context: SourceRequestContext? = null): Document? {
        val xml = rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
                    .uri(URI(feedUrl))
                    .retrieve()
                    .body<String>()
            }.getOrNull()
        } ?: return null
        return runCatching { Jsoup.parse(xml, feedUrl, Parser.xmlParser()) }.getOrNull()
    }

    companion object {
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
