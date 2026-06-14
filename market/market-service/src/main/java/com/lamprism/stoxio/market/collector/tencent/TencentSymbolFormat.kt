package com.lamprism.stoxio.market.collector.tencent

import com.lamprism.stoxio.market.InstrumentType

/**
 * Converts standard symbols to Tencent Finance API format.
 *
 * Tencent uses prefixes like sh, sz, us, hk before the symbol code.
 *
 * @author RollW
 */
object TencentSymbolFormat {

    /**
     * Returns the Tencent-format symbol for the given instrument type and symbol.
     * E.g. ("AAPL", STOCK_US) -> "usAAPL", ("600519", STOCK_CN) -> "sh600519"
     */
    fun format(symbol: String, type: InstrumentType): String = when (type) {
        InstrumentType.STOCK_US -> "us$symbol"
        InstrumentType.STOCK_HK -> "hk$symbol"
        InstrumentType.STOCK_CN -> if (isShanghai(symbol)) "sh$symbol" else "sz$symbol"
        InstrumentType.INDEX -> formatIndex(symbol)
        InstrumentType.BOND -> if (isShanghai(symbol)) "sh$symbol" else "sz$symbol"
        InstrumentType.FUND -> if (isShanghai(symbol)) "sh$symbol" else "sz$symbol"
        else -> symbol
    }

    private fun formatIndex(symbol: String): String {
        val mapped = INTERNATIONAL_INDEX_MAP[symbol.uppercase()]
        if (mapped != null) {
            return mapped
        }
        return if (isShanghai(symbol)) "sh$symbol" else "sz$symbol"
    }

    private fun isShanghai(code: String): Boolean {
        val c = code.take(3)
        return code.startsWith("6") ||
            code.startsWith("9") ||
            code.startsWith("5") ||
            c == "000" ||
            c == "880"
    }

    private val INTERNATIONAL_INDEX_MAP = mapOf(
        "NDX" to "usNDX",
        "SPX" to "usINX",
        "DJIA" to "usDJI",
        "IXIC" to "usIXIC",
        "HSI" to "hkHSI",
        "HSCEI" to "hkHSCEI",
        "N225" to "jpN225",
        "FTSE" to "ukFTSE",
        "DAX" to "deDAX",
        "CAC" to "frCAC",
    )
}
