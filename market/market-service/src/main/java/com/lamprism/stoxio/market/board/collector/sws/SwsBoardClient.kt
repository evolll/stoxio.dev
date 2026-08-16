package com.lamprism.stoxio.market.board.collector.sws

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * Client for SWS Research index component endpoints.
 *
 * @author RollW
 */
@Service
class SwsBoardClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getComponents(indexCode: String, context: SourceRequestContext? = null): String {
        val uri = UriComponentsBuilder.fromUriString(COMPONENT_URL)
            .queryParam("swindexcode", indexCode)
            .queryParam("page", 1)
            .queryParam("page_size", PAGE_SIZE)
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf(
                    "Accept" to "application/json",
                    "Referer" to "$DETAIL_REFERER_PREFIX$indexCode",
                    "Origin" to ORIGIN,
                ),
            ),
        ).requireResponse().bodyAsString()
    }

    companion object {
        private const val COMPONENT_URL =
            "https://www.swsresearch.com/institute-sw/api/index_publish/details/component_stocks/"
        private const val DETAIL_REFERER_PREFIX =
            "https://www.swsresearch.com/institute_sw/allIndex/releasedIndex/releasedetail?code="
        private const val ORIGIN = "https://www.swsresearch.com"
        private const val PAGE_SIZE = 10_000
        private const val MIN_REQUEST_INTERVAL_MS = 400L
        private const val REQUEST_JITTER_MS = 200L
    }
}
