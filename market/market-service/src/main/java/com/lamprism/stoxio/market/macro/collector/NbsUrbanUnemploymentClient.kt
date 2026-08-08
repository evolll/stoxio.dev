package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.time.YearMonth
import java.util.Locale
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * Reads monthly national urban surveyed unemployment data from China's National Bureau of Statistics.
 *
 * @author RollW
 */
@Service
class NbsUrbanUnemploymentClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS)

    fun getObservations(
        start: YearMonth,
        end: YearMonth,
        context: SourceRequestContext? = null,
    ): String {
        val request = RequestPayload(
            cid = CATALOG_ID,
            indicatorIds = listOf(INDICATOR_ID),
            daCatalogId = "",
            das = listOf(Area(NATIONAL_AREA_NAME, NATIONAL_AREA_CODE)),
            dts = listOf("${periodCode(start)}-${periodCode(end)}"),
            showType = "1",
            rootId = ROOT_ID,
        )
        return rateLimiter.throttled {
            httpClient.post(context)
                .uri(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .header(HttpHeaders.REFERER, REFERER)
                .body(request)
                .retrieve()
                .body<String>()
                .orEmpty()
        }
    }

    private fun periodCode(month: YearMonth): String =
        String.format(Locale.ROOT, "%04d%02dMM", month.year, month.monthValue)

    private data class RequestPayload(
        val cid: String,
        val indicatorIds: List<String>,
        val daCatalogId: String,
        val das: List<Area>,
        val dts: List<String>,
        val showType: String,
        val rootId: String,
    )

    private data class Area(
        val text: String,
        val value: String,
    )

    companion object {
        const val INDICATOR_ID = "3888eac6062945a79c8a27e5f13d4953"

        private const val BASE_URL =
            "https://data.stats.gov.cn/dg/website/publicrelease/web/external/stream/esData"
        private const val ORIGIN = "https://data.stats.gov.cn"
        private const val REFERER = "https://data.stats.gov.cn/dg/website/page.html#/pc/national/monthData"
        private const val CATALOG_ID = "ee3b7046b390415b9b7745e3d16f6052"
        private const val ROOT_ID = "fc982599aa684be7969d7b90b1bd0e84"
        private const val NATIONAL_AREA_NAME = "\u5168\u56fd"
        private const val NATIONAL_AREA_CODE = "000000000000"
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
    }
}
