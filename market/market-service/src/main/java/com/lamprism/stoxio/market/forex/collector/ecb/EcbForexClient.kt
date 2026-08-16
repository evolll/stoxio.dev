package com.lamprism.stoxio.market.forex.collector.ecb

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for the ECB Data Portal SDMX API.
 *
 * @author RollW
 */
@Service
class EcbForexClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getCsv(
        flow: String,
        key: String,
        observations: Int,
        context: SourceRequestContext? = null,
    ): String? {
        val uri = UriComponentsBuilder.fromUriString(BASE_URL)
            .pathSegment(flow, key)
            .queryParam("lastNObservations", observations)
            .queryParam("format", "csvdata")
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
        private const val BASE_URL = "https://data-api.ecb.europa.eu/service/data"
        private const val MIN_REQUEST_INTERVAL_MS = 700L
    }
}
