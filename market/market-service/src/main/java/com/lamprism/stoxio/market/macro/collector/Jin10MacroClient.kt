package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * Reads the paged economic-report feed used by AKShare's Jin10 macro adapters.
 *
 * The feed returns a small JSON page and accepts [maxDate] as its backward pagination cursor. Keeping
 * pagination here lets the collector remain focused on region and indicator mapping.
 *
 * @author RollW
 */
@Service
class Jin10MacroClient(
    private val httpClient: ExternalHttpClient,
    private val clock: Clock,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS)

    fun getPage(
        attributeId: String,
        maxDate: LocalDate?,
        context: SourceRequestContext? = null,
    ): String {
        val uri = URI(
            "$BASE_URL?max_date=${maxDate ?: ""}" +
                    "&category=ec&attr_id=$attributeId&_=${Instant.now(clock).toEpochMilli()}",
        )
        return rateLimiter.throttled {
            httpClient.get(context)
                .uri(uri)
                .header("User-Agent", USER_AGENT)
                .header("x-app-id", APP_ID)
                .header("x-csrf-token", CSRF_TOKEN)
                .header("x-version", VERSION)
                .retrieve()
                .body<String>()
                .orEmpty()
        }
    }

    companion object {
        private const val BASE_URL = "https://datacenter-api.jin10.com/reports/list_v2"
        private const val APP_ID = "rU6QIu7JHe2gOUeR"
        private const val CSRF_TOKEN = "x-csrf-token"
        private const val VERSION = "1.0.0"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
        private const val MIN_REQUEST_INTERVAL_MS = 600L
    }
}
