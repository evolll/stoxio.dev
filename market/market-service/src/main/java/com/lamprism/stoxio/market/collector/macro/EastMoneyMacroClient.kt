package com.lamprism.stoxio.market.collector.macro

import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for the EastMoney datacenter macro-economic data API.
 *
 * The datacenter-web endpoint returns paginated JSON reports for indicators like GDP, CPI, PPI,
 * PMI, M2 and LPR. Each report is identified by a reportName and returns an array of data rows
 * sorted by reporting date.
 *
 * @author RollW
 */
@Service
class EastMoneyMacroClient(
    private val restClient: RestClient,
) {

    /**
     * Fetches one page of macro-economic data for the given report.
     *
     * @param reportName the EastMoney report identifier, e.g. "RPT_ECONOMY_GDP"
     * @param pageSize maximum rows per page
     * @param pageNumber 1-based page number
     * @return the raw JSON response body
     */
    fun getReport(reportName: String, pageSize: Int, pageNumber: Int): String =
        restClient.get()
            .uri(BASE_URL) { builder ->
                builder
                    .queryParam("reportName", reportName)
                    .queryParam("columns", "ALL")
                    .queryParam("pageSize", pageSize)
                    .queryParam("pageNumber", pageNumber)
                    .queryParam("sortColumns", "REPORT_DATE")
                    .queryParam("sortTypes", "-1")
                    .build()
            }
            .retrieve()
            .body(String::class.java) ?: ""

    companion object {
        private const val BASE_URL = "https://datacenter-web.eastmoney.com/api/data/v1/get"
    }
}
