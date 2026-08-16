package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.springframework.stereotype.Service

/**
 * REST client for the EastMoney open-ended fund endpoints.
 *
 * Open-ended funds are priced by unit net value (NAV), not by exchange OHLCV, so they live on
 * different hosts than the push2 quote endpoint:
 *
 * - The estimate endpoint (fundgz.1234567.com.cn) returns a small JSONP wrapper carrying the latest
 *   published NAV (dwjz) and an intraday estimate (gsz), used for the latest quote.
 * - The pingzhongdata endpoint (fund.eastmoney.com) returns a larger JavaScript file whose
 *   Data_netWorthTrend array is the full NAV history, used for the NAV chart.
 *
 * Both return JavaScript text rather than JSON, so the bodies are fetched as bytes and the
 * payload is extracted by [EastMoneyFundParser]. (The estimate host sometimes sends a malformed
 * `Content-Type` like `application/javascript; charset=UTF-8,gbk`; that is neutralized centrally by
 * the response interceptor in MarketHttpConfiguration, so reads here stay simple.)
 *
 * @author RollW
 */
@Service
class EastMoneyFundClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Fetches the JSONP estimate line for [code], for example "jsonpgz({...});".
     *
     * @param code the six-digit fund code, for example "161725"
     * @return the raw response body, or an empty byte array when the body is absent
     */
    fun getEstimate(code: String, context: SourceRequestContext? = null): ByteArray {
        val response = sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                URI.create("$ESTIMATE_URL$code.js?rt=${System.currentTimeMillis()}"),
                context,
                headers = mapOf("Referer" to FUND_REFERER),
            ),
        ).requireResponse()
        return response.body
    }

    /**
     * Fetches the pingzhongdata JavaScript file for [code], which carries the NAV history array.
     *
     * @param code the six-digit fund code, for example "161725"
     * @return the raw response body, or an empty byte array when the body is absent
     */
    fun getNavHistory(code: String, context: SourceRequestContext? = null): ByteArray {
        val response = sourceDefenseChain.execute(
            OutboundHttpRequests.get(URI.create("$HISTORY_URL$code.js"), context),
        ).requireResponse()
        return response.body
    }

    /**
     * Fetches the latest rows from EastMoney's public daily NAV table.
     */
    fun getDailyNav(code: String, rows: Int, context: SourceRequestContext? = null): String {
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                URI.create("$DAILY_NAV_URL?type=lsjz&code=$code&page=1&per=$rows"),
                context,
            ),
        ).requireResponse().bodyAsString()
    }

    companion object {
        private const val ESTIMATE_URL = "https://fundgz.1234567.com.cn/js/"
        private const val FUND_REFERER = "https://fund.eastmoney.com/"
        private const val HISTORY_URL = "https://fund.eastmoney.com/pingzhongdata/"
        private const val DAILY_NAV_URL = "https://fundf10.eastmoney.com/F10DataApi.aspx"
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
