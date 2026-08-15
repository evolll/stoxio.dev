package com.lamprism.stoxio.market.corporate.collector.alphavantage

import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import com.lamprism.stoxio.network.throttle.SourceRequestBudget
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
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
    private val requestBudget: SourceRequestBudget,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getDividends(symbol: String, apiKey: String): String? {
        return get("DIVIDENDS", symbol, apiKey)
    }

    fun getSplits(symbol: String, apiKey: String): String? {
        return get("SPLITS", symbol, apiKey)
    }

    private fun get(function: String, symbol: String, apiKey: String): String? {
        checkBudget()
        return rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(URI("$BASE_URL?function=$function&symbol=${encode(symbol)}&apikey=${encode(apiKey)}"))
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }
    }

    private fun checkBudget() {
        if (!requestBudget.tryAcquire(MINUTE_BUDGET_KEY, Duration.ofMinutes(1), MINUTE_LIMIT) ||
            !requestBudget.tryAcquire(DAY_BUDGET_KEY, Duration.ofDays(1), DAY_LIMIT)
        ) {
            throw SourceHttpException(
                429,
                "Alpha Vantage local request budget exhausted.",
                Duration.ofMinutes(1),
            )
        }
    }

    private fun encode(value: String): String {
        return URLEncoder.encode(value, Charsets.UTF_8)
    }

    companion object {
        private const val BASE_URL = "https://www.alphavantage.co/query"
        private const val MINUTE_BUDGET_KEY = "alphavantage:minute"
        private const val DAY_BUDGET_KEY = "alphavantage:day"
        private const val MINUTE_LIMIT = 5L
        private const val DAY_LIMIT = 25L
        private const val MIN_REQUEST_INTERVAL_MS = 15_000L
        private const val REQUEST_JITTER_MS = 2_000L
    }
}
