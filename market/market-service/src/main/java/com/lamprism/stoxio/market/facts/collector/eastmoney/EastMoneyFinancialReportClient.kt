package com.lamprism.stoxio.market.facts.collector.eastmoney

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * Reads structured financial-report rows from the EastMoney data center.
 *
 * @author RollW
 */
@Service
class EastMoneyFinancialReportClient(
    private val httpClient: ExternalHttpClient,
) {
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun reports(
        reportName: String,
        secuCode: String,
        limit: Int,
        sortColumn: String = "NOTICE_DATE",
        context: SourceRequestContext? = null,
    ): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri(URL) { builder ->
                    builder
                        .queryParam("reportName", reportName)
                        .queryParam("columns", "ALL")
                        .queryParam("filter", "(SECUCODE=\"$secuCode\")")
                        .queryParam("pageNumber", 1)
                        .queryParam("pageSize", limit)
                        .queryParam("sortColumns", sortColumn)
                        .queryParam("sortTypes", -1)
                        .queryParam("source", "WEB")
                        .queryParam("client", "WEB")
                        .build()
                }
                .retrieve()
                .body<String>() ?: ""
        }

    fun organizationProfile(ticker: String, context: SourceRequestContext? = null): String = rateLimiter.throttled {
        httpClient.get(context)
            .uri(URL) { builder ->
                builder
                    .queryParam("reportName", US_PROFILE_REPORT_NAME)
                    .queryParam("columns", "SECUCODE,SECURITY_CODE")
                    .queryParam("filter", "(SECURITY_CODE=\"${ticker.uppercase()}\")")
                    .queryParam("pageNumber", 1)
                    .queryParam("pageSize", 1)
                    .queryParam("source", "WEB")
                    .queryParam("client", "WEB")
                    .build()
            }
            .retrieve()
            .body<String>() ?: ""
    }

    private companion object {
        private const val URL = "https://datacenter-web.eastmoney.com/api/data/v1/get"
        private const val US_PROFILE_REPORT_NAME = "RPT_USF10_INFO_ORGPROFILE"
        private const val MIN_REQUEST_INTERVAL_MS = 400L
        private const val REQUEST_JITTER_MS = 150L
    }
}
