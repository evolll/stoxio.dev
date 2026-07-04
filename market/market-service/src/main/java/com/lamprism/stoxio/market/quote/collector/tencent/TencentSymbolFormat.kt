package com.lamprism.stoxio.market.quote.collector.tencent

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.exchange.cn.CnExchangeSymbol

/**
 * Converts standard symbols to Tencent Finance API format.
 *
 * Tencent uses prefixes like sh, sz, us, hk before the symbol code.
 *
 * @author RollW
 */
object TencentSymbolFormat {

    /**
     * Returns the Tencent-format symbol for the given instrument type, region and symbol.
     * E.g. ("AAPL", STOCK, US) -> "usAAPL", ("600519", STOCK, CN) -> "sh600519"
     */
    fun format(symbol: String, type: InstrumentType, region: Region): String = when (type) {
        InstrumentType.STOCK -> formatStock(symbol, region)
        InstrumentType.INDEX -> formatIndex(symbol)
        InstrumentType.BOND -> formatBond(symbol)
        InstrumentType.FUND -> formatFund(symbol)
        InstrumentType.ETF -> formatEtf(symbol, region)
        else -> symbol
    }

    private fun formatStock(symbol: String, region: Region): String = when (region) {
        Region.US -> "us$symbol"
        Region.HK -> "hk$symbol"
        else -> formatCnStock(symbol)
    }

    private fun formatEtf(symbol: String, region: Region): String = when (region) {
        Region.US -> "us$symbol"
        Region.HK -> "hk$symbol"
        else -> formatFund(symbol)
    }

    private fun formatIndex(symbol: String): String {
        val mapped = INTERNATIONAL_INDEX_MAP[symbol.uppercase()]
        if (mapped != null) {
            return mapped
        }
        return if (CnExchangeSymbol.isShanghaiIndex(symbol)) "sh$symbol" else "sz$symbol"
    }

    private fun formatCnStock(code: String): String {
        return if (CnExchangeSymbol.isShanghaiStock(code)) "sh$code" else "sz$code"
    }

    private fun formatFund(code: String): String {
        return if (CnExchangeSymbol.isShanghaiFund(code)) "sh$code" else "sz$code"
    }

    private fun formatBond(code: String): String {
        return if (CnExchangeSymbol.isShanghaiBond(code)) {
            "sh$code"
        } else {
            "sz$code"
        }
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
