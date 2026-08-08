package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service

/**
 * REST client for the EastMoney fund archive composition endpoint
 * (fundf10.eastmoney.com/FundArchivesDatas.aspx?type=jjcc).
 *
 * The response is a JavaScript assignment `var apidata={ content:"<html table>", ... };` whose
 * content field is an HTML fragment of one or more quarterly composition tables, so the body is fetched
 * as a plain string and the table is extracted by [EastMoneyFundCompositionParser].
 *
 * @author RollW
 */
@Service
class EastMoneyFundCompositionClient(
    private val httpClient: ExternalHttpClient,
) {

    // Shares the fund hosts, so it gets its own throttle independent of the push2 limiter.
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the disclosed-composition document for [code].
     *
     * @param code the six-digit fund code, for example "161725"
     * @param year the reporting year to fetch, or null for only the latest disclosed report. A year
     *        returns every reporting date in that year (so an interim/annual full disclosure can be
     *        reached, not just the latest quarterly top constituents).
     * @param topline caps the rows requested per reporting-date table; full disclosures need a high
     *        cap since they list the whole portfolio rather than the top constituents
     * @return the raw response body, or an empty string when the body is absent
     */
    fun getConstituents(
        code: String,
        year: Int? = null,
        topline: Int = DEFAULT_TOPLINE,
        context: SourceRequestContext? = null,
    ): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri(COMPOSITION_URL) { builder ->
                    builder
                        .queryParam("type", "jjcc")
                        .queryParam("code", code)
                        .queryParam("topline", topline)
                        .queryParam("year", year?.toString() ?: "")
                        .queryParam("month", "")
                        .build()
                }
                .header("Referer", "https://fundf10.eastmoney.com/ccmx_$code.html")
                .retrieve()
                .body(String::class.java) ?: ""
        }

    companion object {
        private const val COMPOSITION_URL = "https://fundf10.eastmoney.com/FundArchivesDatas.aspx"
        private const val DEFAULT_TOPLINE = 50
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
