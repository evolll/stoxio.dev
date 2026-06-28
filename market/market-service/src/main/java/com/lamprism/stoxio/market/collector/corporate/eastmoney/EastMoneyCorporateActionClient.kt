package com.lamprism.stoxio.market.collector.corporate.eastmoney

import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for EastMoney corporate action reports.
 *
 * @author RollW
 */
@Service
class EastMoneyCorporateActionClient(
    private val restClient: RestClient,
) {

    fun getShareBonusDetail(code: String): String {
        return restClient.get()
            .uri(BASE_URL) { builder ->
                builder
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
            }
            .retrieve()
            .body(String::class.java) ?: ""
    }

    companion object {
        private const val BASE_URL = "https://datacenter-web.eastmoney.com/api/data/v1/get"
        private const val PAGE_SIZE = "500"
    }
}
