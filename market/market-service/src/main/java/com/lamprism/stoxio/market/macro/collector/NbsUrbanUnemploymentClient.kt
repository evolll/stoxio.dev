package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import java.net.URI
import java.time.YearMonth
import java.util.Locale
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Reads monthly national urban surveyed unemployment data from China's National Bureau of Statistics.
 *
 * @author RollW
 */
@Service
class NbsUrbanUnemploymentClient(
    private val sourceDefenseChain: SourceDefenseChain,
    private val objectMapper: ObjectMapper,
) {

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
        val headers = HttpHeaders().apply {
            contentType = MediaType.APPLICATION_JSON
            set(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
            set(HttpHeaders.ORIGIN, ORIGIN)
            set(HttpHeaders.REFERER, REFERER)
        }
        return sourceDefenseChain.execute(
            OutboundHttpRequest(
                uri = URI.create(BASE_URL),
                method = HttpMethod.POST,
                headers = headers,
                body = objectMapper.writeValueAsBytes(request),
                sourceRequestContext = context,
                preferredChannelId = context?.channelId,
            ),
        ).requireResponse().bodyAsString()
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
