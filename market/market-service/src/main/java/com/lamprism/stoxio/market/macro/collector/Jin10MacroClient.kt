package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import org.springframework.stereotype.Service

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
    private val sourceDefenseChain: SourceDefenseChain,
    private val clock: Clock,
) {

    fun getPage(
        attributeId: String,
        maxDate: LocalDate?,
        context: SourceRequestContext? = null,
    ): String {
        val uri = URI(
            "$BASE_URL?max_date=${maxDate ?: ""}" +
                    "&category=ec&attr_id=$attributeId&_=${Instant.now(clock).toEpochMilli()}",
        )
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf(
                    "User-Agent" to USER_AGENT,
                    "x-app-id" to APP_ID,
                    "x-csrf-token" to CSRF_TOKEN,
                    "x-version" to VERSION,
                ),
            ),
        ).requireResponse().bodyAsString()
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
