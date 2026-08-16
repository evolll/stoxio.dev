package com.lamprism.stoxio.market.corporate.collector.alphavantage

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for Alpha Vantage corporate action endpoints.
 *
 * @author RollW
 */
@Service
class AlphaVantageCorporateActionClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getDividends(symbol: String, apiKey: String): String? {
        return get("DIVIDENDS", symbol, apiKey)
    }

    fun getSplits(symbol: String, apiKey: String): String? {
        return get("SPLITS", symbol, apiKey)
    }

    private fun get(function: String, symbol: String, apiKey: String): String? {
        val uri = UriComponentsBuilder.fromUriString(BASE_URL)
            .queryParam("function", function)
            .queryParam("symbol", symbol)
            .queryParam("apikey", apiKey)
            .build(true)
            .toUri()
        return runCatching {
            sourceDefenseChain.execute(OutboundHttpRequests.get(uri)).requireResponse().bodyAsString()
        }.getOrNull()
    }

    companion object {
        private const val BASE_URL = "https://www.alphavantage.co/query"
        private const val MIN_REQUEST_INTERVAL_MS = 15_000L
        private const val REQUEST_JITTER_MS = 2_000L
    }
}
