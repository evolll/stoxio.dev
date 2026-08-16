package com.lamprism.stoxio.market.quote.collector.dexscreener

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service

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
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Searches decentralized-exchange pairs matching [query].
     */
    fun searchPairs(query: String, context: SourceRequestContext? = null): String? {
        val uri = URI("$BASE_URL?q=${encode(query)}")
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri, context),
            ).requireResponse().bodyAsString()
        }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://api.dexscreener.com/latest/dex/search"
        private const val MIN_REQUEST_INTERVAL_MS = 250L
        private const val REQUEST_JITTER_MS = 75L
    }
}
