package com.lamprism.stoxio.market.corporate.collector.alphavantage

import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for Alpha Vantage corporate action endpoints.
 *
 * @author RollW
 */
@Service
class AlphaVantageCorporateActionClient(
    private val restClient: RestClient,
) {

    fun getDividends(symbol: String, apiKey: String): String? {
        return get("DIVIDENDS", symbol, apiKey)
    }

    fun getSplits(symbol: String, apiKey: String): String? {
        return get("SPLITS", symbol, apiKey)
    }

    private fun get(function: String, symbol: String, apiKey: String): String? {
        return runCatching {
            restClient.get()
                .uri(URI("$BASE_URL?function=$function&symbol=${encode(symbol)}&apikey=${encode(apiKey)}"))
                .retrieve()
                .body(String::class.java)
        }.getOrNull()
    }

    private fun encode(value: String): String {
        return URLEncoder.encode(value, Charsets.UTF_8)
    }

    companion object {
        private const val BASE_URL = "https://www.alphavantage.co/query"
    }
}
