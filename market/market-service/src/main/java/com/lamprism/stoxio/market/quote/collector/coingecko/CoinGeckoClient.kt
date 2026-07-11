package com.lamprism.stoxio.market.quote.collector.coingecko

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/**
 * REST client for CoinGecko public market-data endpoints.
 *
 * @author RollW
 */
@Service
class CoinGeckoClient(
    private val restClient: RestClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getSimplePrice(coinId: String): String? {
        val uri = URI("$BASE_URL/simple/price?ids=${encode(coinId)}&vs_currencies=usd&include_24hr_change=true")
        return get(uri)
    }

    fun getOhlc(coinId: String, days: Int): String? {
        val uri = URI("$BASE_URL/coins/${encode(coinId)}/ohlc?vs_currency=usd&days=$days")
        return get(uri)
    }

    private fun get(uri: URI): String? {
        return rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(uri)
                    .retrieve()
                    .body<String>()
            }.getOrNull()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://api.coingecko.com/api/v3"
        private const val MIN_REQUEST_INTERVAL_MS = 2500L
        private const val REQUEST_JITTER_MS = 500L
    }
}
