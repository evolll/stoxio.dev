package com.lamprism.stoxio.market.forex.collector.erapi

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for open.er-api.com free exchange-rate snapshots.
 *
 * @author RollW
 */
@Service
class ErApiForexClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getLatest(base: String, context: SourceRequestContext? = null): String? {
        val uri = UriComponentsBuilder.fromUriString(BASE_URL)
            .pathSegment(base)
            .build(true)
            .toUri()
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
        private const val BASE_URL = "https://open.er-api.com/v6/latest"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 200L
    }
}
