package com.lamprism.stoxio.market.forex.collector.frankfurter

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.net.URLEncoder
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * REST client for Frankfurter daily exchange rates.
 *
 * @author RollW
 */
@Service
class FrankfurterForexClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getLatest(base: String, quote: String, context: SourceRequestContext? = null): String? {
        val uri = URI("$BASE_URL/latest?from=${encode(base)}&to=${encode(quote)}")
        return get(uri, context)
    }

    fun getHistory(
        base: String,
        quote: String,
        startDate: LocalDate,
        endDate: LocalDate,
        context: SourceRequestContext? = null,
    ): String? {
        val path = "${startDate}..${endDate}"
        val uri = URI("$BASE_URL/$path?from=${encode(base)}&to=${encode(quote)}")
        return get(uri, context)
    }

    private fun get(uri: URI, context: SourceRequestContext?): String? {
        return rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
                    .uri(uri)
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://api.frankfurter.app"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 200L
    }
}
