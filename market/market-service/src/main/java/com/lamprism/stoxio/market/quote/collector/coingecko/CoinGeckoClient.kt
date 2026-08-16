package com.lamprism.stoxio.market.quote.collector.coingecko

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service

/**
 * REST client for CoinGecko public market-data endpoints.
 *
 * @author RollW
 */
@Service
class CoinGeckoClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getSimplePrice(coinId: String, context: SourceRequestContext? = null): String? {
        val uri = URI("$BASE_URL/simple/price?ids=${encode(coinId)}&vs_currencies=usd&include_24hr_change=true")
        return get(uri, context)
    }

    fun getOhlc(coinId: String, days: Int, context: SourceRequestContext? = null): String? {
        val uri = URI("$BASE_URL/coins/${encode(coinId)}/ohlc?vs_currency=usd&days=$days")
        return get(uri, context)
    }

    private fun get(uri: URI, context: SourceRequestContext?): String? =
        runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri, context),
            ).requireResponse().bodyAsString()
        }.getOrNull()

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://api.coingecko.com/api/v3"
        private const val MIN_REQUEST_INTERVAL_MS = 2500L
        private const val REQUEST_JITTER_MS = 500L
    }
}
