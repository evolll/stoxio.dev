package com.lamprism.stoxio.market.forex.collector.frankfurter

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.time.LocalDate
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for Frankfurter daily exchange rates.
 *
 * @author RollW
 */
@Service
class FrankfurterForexClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getLatest(base: String, quote: String, context: SourceRequestContext? = null): String? {
        val uri = UriComponentsBuilder.fromUriString(BASE_URL)
            .pathSegment("latest")
            .queryParam("from", base)
            .queryParam("to", quote)
            .build(true)
            .toUri()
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
        val uri = UriComponentsBuilder.fromUriString(BASE_URL)
            .pathSegment(path)
            .queryParam("from", base)
            .queryParam("to", quote)
            .build(true)
            .toUri()
        return get(uri, context)
    }

    private fun get(uri: URI, context: SourceRequestContext?): String? {
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(
                    uri = uri,
                    context = context,
                ),
            ).requireResponse().bodyAsString()
        }.getOrNull()
    }

    companion object {
        private const val BASE_URL = "https://api.frankfurter.app"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 200L
    }
}
