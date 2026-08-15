package com.lamprism.stoxio.market.quote.collector.coingecko

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import com.lamprism.stoxio.network.throttle.SourceRequestBudget
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * REST client for CoinGecko public market-data endpoints.
 *
 * @author RollW
 */
@Service
class CoinGeckoClient(
    private val httpClient: ExternalHttpClient,
    private val requestBudget: SourceRequestBudget,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getSimplePrice(coinId: String, context: SourceRequestContext? = null): String? {
        val uri = URI("$BASE_URL/simple/price?ids=${encode(coinId)}&vs_currencies=usd&include_24hr_change=true")
        return get(uri, context)
    }

    fun getOhlc(coinId: String, days: Int, context: SourceRequestContext? = null): String? {
        val uri = URI("$BASE_URL/coins/${encode(coinId)}/ohlc?vs_currency=usd&days=$days")
        return get(uri, context)
    }

    private fun get(uri: URI, context: SourceRequestContext?): String? {
        if (!requestBudget.tryAcquire(DAY_BUDGET_KEY, Duration.ofDays(1), DAY_LIMIT)) {
            throw SourceHttpException(429, "CoinGecko local request budget exhausted.", Duration.ofHours(1))
        }
        return rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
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
        private const val DAY_BUDGET_KEY = "coingecko:day"
        private const val DAY_LIMIT = 500L
    }
}
