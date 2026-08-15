package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import com.lamprism.stoxio.network.throttle.SourceRequestBudget
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * REST client for the FRED (St. Louis Fed) series-observations API.
 *
 * FRED serves authoritative US macro series (GDP, CPI, FEDFUNDS, ...) as JSON. It needs a free API
 * key supplied per call so a runtime config change takes effect without rebuilding the bean. The
 * request asks for a bounded recent window rather than full history, and a light throttle keeps
 * bursts polite.
 *
 * @author RollW
 */
@Service
class FredClient(
    private val httpClient: ExternalHttpClient,
    private val requestBudget: SourceRequestBudget,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS)

    /**
     * Fetches recent observations for [seriesId] as raw JSON, or null when the request fails.
     * Observations are requested newest-first and capped so only the recent window is pulled.
     */
    fun getObservations(
        seriesId: String,
        apiKey: String,
        context: SourceRequestContext? = null,
    ): String? {
        if (!requestBudget.tryAcquire(BUDGET_KEY, Duration.ofMinutes(1), MINUTE_LIMIT)) {
            throw SourceHttpException(429, "FRED local request budget exhausted.", Duration.ofMinutes(1))
        }
        val uri = URI(
            "$OBSERVATIONS_URL?series_id=${encode(seriesId)}" +
                    "&api_key=${encode(apiKey)}" +
                    "&file_type=json&sort_order=desc&limit=$LIMIT",
        )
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
        private const val OBSERVATIONS_URL = "https://api.stlouisfed.org/fred/series/observations"
        private const val LIMIT = 500
        private const val BUDGET_KEY = "fred:minute"
        private const val MINUTE_LIMIT = 100L
        private const val MIN_REQUEST_INTERVAL_MS = 600L
    }
}
