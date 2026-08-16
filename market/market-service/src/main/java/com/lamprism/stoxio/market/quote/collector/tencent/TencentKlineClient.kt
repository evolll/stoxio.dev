package com.lamprism.stoxio.market.quote.collector.tencent

import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for Tencent Finance K-line API (proxy.finance.qq.com).
 * Used as a fallback when EastMoney's push2 K-line endpoint is unavailable.
 *
 * The Tencent API returns OHLCV bars in a JSON structure. The selected series is either
 * `qfqday` for forward-adjusted data or `day` for raw data:
 * ```
 * { "data": { "<symbol>": { "qfqday": [["date","open","close","high","low","volume",...], ...] } } }
 * ```
 *
 * Symbol format:
 * - Chinese A-shares: `sh600519`, `sz000001`
 * - US stocks: `usAAPL`, `usTSLA`
 * - HK stocks: `hk00700`
 *
 * @author RollW
 */
@Service
class TencentKlineClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Fetches daily K-line data for the given symbol.
     *
     * @param symbol the Tencent-format symbol (e.g. "usAAPL", "sh600519")
     * @param adjustmentBasis price adjustment basis requested from Tencent
     * @param limit max number of bars to return
     * @return raw JSON response body
     */
    fun getDailyKline(
        symbol: String,
        adjustmentBasis: CandleAdjustmentBasis,
        limit: Int = 30,
        context: SourceRequestContext? = null,
    ): String {
        val uri = UriComponentsBuilder.fromUriString(KLINE_URL)
            .queryParam("param", "$symbol,day,,,$limit,${adjustmentParameter(adjustmentBasis)}")
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(uri, context),
        ).requireResponse().bodyAsString()
    }

    private fun adjustmentParameter(adjustmentBasis: CandleAdjustmentBasis): String = when (adjustmentBasis) {
        CandleAdjustmentBasis.FORWARD_ADJUSTED -> "qfq"
        CandleAdjustmentBasis.RAW -> "day"
        else -> throw IllegalArgumentException("Tencent daily K-line does not support $adjustmentBasis.")
    }

    companion object {
        private const val KLINE_URL = "https://proxy.finance.qq.com/ifzqgtimg/appstock/app/newfqkline/get"
        private const val MIN_REQUEST_INTERVAL_MS = 300L
        private const val REQUEST_JITTER_MS = 150L
    }
}
