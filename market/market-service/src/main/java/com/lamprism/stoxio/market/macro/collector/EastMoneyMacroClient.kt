package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service

/**
 * REST client for the EastMoney datacenter macroeconomic data API.
 *
 * The datacenter-web endpoint returns paginated JSON reports for indicators like GDP, CPI, PPI,
 * PMI, M2 and LPR. Each report is identified by a reportName and returns an array of data rows
 * sorted by reporting date.
 *
 * @author RollW
 */
@Service
class EastMoneyMacroClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches one page of macroeconomic data for the given report.
     *
     * @param reportName the EastMoney report identifier, e.g. "RPT_ECONOMY_GDP"
     * @param pageSize maximum rows per page
     * @param pageNumber 1-based page number
     * @return the raw JSON response body
     */
    fun getReport(
        reportName: String,
        pageSize: Int,
        pageNumber: Int,
        context: SourceRequestContext? = null,
    ): String =
        rateLimiter.throttled {
            httpClient.get(context)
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
        }

    companion object {
        private const val BASE_URL = "https://datacenter-web.eastmoney.com/api/data/v1/get"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 200L
    }
}
