package com.lamprism.stoxio.market.board.collector.sws

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service

/**
 * Client for SWS Research index component endpoints.
 *
 * @author RollW
 */
@Service
class SwsBoardClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getComponents(indexCode: String, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri(COMPONENT_URL) { builder ->
                    builder
                        .queryParam("swindexcode", indexCode)
                        .queryParam("page", 1)
                        .queryParam("page_size", PAGE_SIZE)
                        .build()
                }
                .headers { headers ->
                    headers.set("Accept", "application/json")
                }
                .header("Referer", "$DETAIL_REFERER_PREFIX$indexCode")
                .header("Origin", ORIGIN)
                .retrieve()
                .body(String::class.java) ?: ""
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
