package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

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
    private val sourceDefenseChain: SourceDefenseChain,
) {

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
    ): String {
        val uri = UriComponentsBuilder.fromUriString(COMPOSITION_URL)
            .queryParam("type", "jjcc")
            .queryParam("code", code)
            .queryParam("topline", topline)
            .queryParam("year", year?.toString() ?: "")
            .queryParam("month", "")
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf("Referer" to "https://fundf10.eastmoney.com/ccmx_$code.html"),
            ),
        ).requireResponse().bodyAsString()
    }

    companion object {
        private const val COMPOSITION_URL = "https://fundf10.eastmoney.com/FundArchivesDatas.aspx"
        private const val DEFAULT_TOPLINE = 50
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
