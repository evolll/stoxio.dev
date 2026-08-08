package com.lamprism.stoxio.market.forex.collector.erapi

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service

/**
 * REST client for open.er-api.com free exchange-rate snapshots.
 *
 * @author RollW
 */
@Service
class ErApiForexClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getLatest(base: String, context: SourceRequestContext? = null): String? {
        val uri = URI("$BASE_URL/${encode(base)}")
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
        private const val BASE_URL = "https://open.er-api.com/v6/latest"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 200L
    }
}
