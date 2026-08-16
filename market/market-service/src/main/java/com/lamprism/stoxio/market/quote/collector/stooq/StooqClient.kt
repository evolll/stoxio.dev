package com.lamprism.stoxio.market.quote.collector.stooq

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service

/**
 * REST client for Stooq's daily historical CSV endpoint (stooq.com).
 *
 * Stooq returns a plain CSV of daily bars (`Date,Open,High,Low,Close,Volume`) with no API key. It is
 * a last-resort historical source: it has no realtime quote feed, so this client serves candles
 * only.
 *
 * @author RollW
 */
@Service
class StooqClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Fetches the daily CSV history for [stooqSymbol] (for example "aapl.us"), returning the raw CSV
     * body, or null when the request fails or carries no rows.
     */
    fun getDailyCsv(stooqSymbol: String, context: SourceRequestContext? = null): String? {
        val uri = URI("$CSV_URL?s=${encode(stooqSymbol)}&i=d")
        val body = runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri, context),
            ).requireResponse().bodyAsString()
        }.getOrNull()
        // Stooq answers an unknown symbol or an exceeded quota with a one-line body and no header,
        // so a body without the expected header carries no usable rows.
        if (body.isNullOrBlank() || !body.startsWith(CSV_HEADER_PREFIX, ignoreCase = true)) {
            return null
        }
        return body
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val CSV_URL = "https://stooq.com/q/d/l/"
        private const val CSV_HEADER_PREFIX = "Date,"
        private const val MIN_REQUEST_INTERVAL_MS = 2_000L
        private const val REQUEST_JITTER_MS = 500L
    }
}
