package com.lamprism.stoxio.market.quote.collector.tencent

import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for Tencent Finance K-line API (proxy.finance.qq.com).
 * Used as a fallback when EastMoney's push2 K-line endpoint is unavailable.
 *
 * The Tencent API returns OHLCV bars in a JSON structure:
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
    private val restClient: RestClient,
) {

    /**
     * Fetches daily K-line data for the given symbol.
     *
     * @param symbol the Tencent-format symbol (e.g. "usAAPL", "sh600519")
     * @param limit max number of bars to return
     * @return raw JSON response body
     */
    fun getDailyKline(symbol: String, limit: Int = 30): String =
        restClient.get()
            .uri(KLINE_URL) { builder ->
                builder
                    .queryParam("param", "$symbol,day,,,$limit,qfq")
                    .build()
            }
            .retrieve()
            .body(String::class.java) ?: ""

    companion object {
        private const val KLINE_URL = "https://proxy.finance.qq.com/ifzqgtimg/appstock/app/newfqkline/get"
    }
}
