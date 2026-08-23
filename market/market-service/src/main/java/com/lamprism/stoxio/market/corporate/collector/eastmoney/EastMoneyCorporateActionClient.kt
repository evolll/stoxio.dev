package com.lamprism.stoxio.market.corporate.collector.eastmoney

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for EastMoney corporate action reports.
 *
 * @author RollW
 */
@Service
class EastMoneyCorporateActionClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getShareBonusDetail(code: String): ByteArray {
        val uri = UriComponentsBuilder.fromUriString(BASE_URL)
            .queryParam("sortColumns", "REPORT_DATE")
            .queryParam("sortTypes", "-1")
            .queryParam("pageSize", PAGE_SIZE)
            .queryParam("pageNumber", "1")
            .queryParam("reportName", "RPT_SHAREBONUS_DET")
            .queryParam("columns", "ALL")
            .queryParam("quoteColumns", "")
            .queryParam("source", "WEB")
            .queryParam("client", "WEB")
            .queryParam("filter", "(SECURITY_CODE=\"$code\")")
            .build()
            .encode()
            .toUri()
        return sourceDefenseChain.execute(OutboundHttpRequests.get(uri)).requireResponse().body
    }

    companion object {
        private const val BASE_URL = "https://datacenter-web.eastmoney.com/api/data/v1/get"
        private const val PAGE_SIZE = "500"
        private const val MIN_REQUEST_INTERVAL_MS = 400L
        private const val REQUEST_JITTER_MS = 150L
    }
}
