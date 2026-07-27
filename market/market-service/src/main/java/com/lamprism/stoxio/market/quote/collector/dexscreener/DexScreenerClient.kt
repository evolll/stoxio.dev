package com.lamprism.stoxio.market.quote.collector.dexscreener

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for DEX Screener's public pair-search endpoint.
 *
 * The endpoint exposes prices indexed from decentralized-exchange activity across supported
 * blockchains. The client deliberately returns the raw response so pair selection and validation
 * remain in the market layer rather than in the transport layer.
 *
 * @author RollW
 */
@Service
class DexScreenerClient(
    private val restClient: RestClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Searches decentralized-exchange pairs matching [query].
     */
    fun searchPairs(query: String): String? {
        val uri = URI("$BASE_URL?q=${encode(query)}")
        return rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://api.dexscreener.com/latest/dex/search"
        private const val MIN_REQUEST_INTERVAL_MS = 250L
        private const val REQUEST_JITTER_MS = 75L
    }
}
