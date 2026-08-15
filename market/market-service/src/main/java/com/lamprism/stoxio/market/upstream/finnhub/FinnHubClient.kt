package com.lamprism.stoxio.market.upstream.finnhub

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import com.lamprism.stoxio.network.throttle.SourceRequestBudget
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
import org.springframework.stereotype.Service

/**
 * REST client for the FinnHub stock API (finnhub.io).
 *
 * Only the free-tier endpoints are used. Realtime quotes, company profile v2, and news are available
 * on that tier; candle endpoints are served by other collectors. The API key is supplied per call
 * so a runtime config change takes effect without rebuilding the bean.
 *
 * @author RollW
 */
@Service
class FinnHubClient(
    private val httpClient: ExternalHttpClient,
    private val requestBudget: SourceRequestBudget,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the realtime quote for [symbol] (a US ticker such as "AAPL"), returning the raw JSON
     * body, or null when the request fails. [apiKey] is the FinnHub token.
     */
    fun getQuote(symbol: String, apiKey: String, context: SourceRequestContext? = null): String? {
        return get("$BASE_URL/quote?symbol=${encode(symbol)}&token=${encode(apiKey)}", context)
    }

    /**
     * Fetches the free company profile for [symbol], including FinnHub's broad industry label.
     */
    fun getCompanyProfile(symbol: String, apiKey: String, context: SourceRequestContext? = null): String? {
        return get("$BASE_URL/stock/profile2?symbol=${encode(symbol)}&token=${encode(apiKey)}", context)
    }

    /**
     * Fetches company news for [symbol] published between [from] and [to] (both `YYYY-MM-DD`),
     * returning the raw JSON array body, or null on failure.
     */
    fun getCompanyNews(
        symbol: String,
        from: String,
        to: String,
        apiKey: String,
        context: SourceRequestContext? = null,
    ): String? {
        return get(
            "$BASE_URL/company-news?symbol=${encode(symbol)}" +
                    "&from=${encode(from)}&to=${encode(to)}&token=${encode(apiKey)}",
            context,
        )
    }

    /**
     * Fetches the general/market news feed for [category] (one of general, forex, crypto, merger),
     * returning the raw JSON array body, or null on failure.
     */
    fun getMarketNews(category: String, apiKey: String, context: SourceRequestContext? = null): String? {
        return get("$BASE_URL/news?category=${encode(category)}&token=${encode(apiKey)}", context)
    }

    private fun get(url: String, context: SourceRequestContext?): String? {
        if (!requestBudget.tryAcquire(BUDGET_KEY, Duration.ofMinutes(1), MINUTE_LIMIT)) {
            throw SourceHttpException(429, "FinnHub local request budget exhausted.", Duration.ofMinutes(1))
        }
        return rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
                    .uri(URI(url))
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://finnhub.io/api/v1"
        private const val BUDGET_KEY = "finnhub:minute"
        private const val MINUTE_LIMIT = 60L
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 150L
    }
}
