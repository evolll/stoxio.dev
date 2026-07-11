package com.lamprism.stoxio.market.facts.collector.baidu

/**
 * Valuation dimensions exposed by Baidu's stock chart API.
 *
 * @author RollW
 */
enum class BaiduValuationMetric(
    val query: String,
) {
    PE_TTM("市盈率(TTM)"),
    PB("市净率"),
    MARKET_CAPITALIZATION("总市值"),
}
