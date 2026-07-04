package com.lamprism.stoxio.market.quote.collector.sina

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.exchange.cn.CnExchangeSymbol

/**
 * Converts canonical instrument codes to Sina Finance API symbol format.
 *
 * Returns null when the code cannot be mapped to a valid Sina symbol, which signals the caller to
 * skip this source rather than send a request that will inevitably fail.
 *
 * @author RollW
 */
object SinaSymbolFormat {

    fun format(code: String, type: InstrumentType, region: Region): String? = when (type) {
        InstrumentType.STOCK -> formatStock(code, region)
        InstrumentType.INDEX -> formatIndex(code)
        InstrumentType.ETF -> formatEtf(code, region)
        InstrumentType.BOND -> formatBond(code)
        InstrumentType.FUTURES -> formatFutures(code)
        else -> null
    }

    fun formatForKline(code: String, type: InstrumentType, region: Region): String? = when {
        type == InstrumentType.STOCK && region == Region.US -> "gb_${code.lowercase()}"
        else -> format(code, type, region)
    }

    private fun formatStock(code: String, region: Region): String? = when (region) {
        Region.US -> "gb_${code.lowercase()}"
        Region.HK -> "rt_hk$code"
        Region.CN -> formatCnStock(code)
        Region.GLOBAL -> null
    }

    private fun formatEtf(code: String, region: Region): String? = when (region) {
        Region.US -> "gb_${code.lowercase()}"
        Region.HK -> "rt_hk$code"
        Region.CN -> formatCnFund(code)
        Region.GLOBAL -> null
    }

    private fun formatFutures(code: String): String? {
        val product = code.takeWhile { it.isLetter() }
        val digits = code.substring(product.length)
        if (product.isEmpty() || digits.length != 4 || !digits.all { it.isDigit() }) {
            return null
        }
        val month = digits.substring(2).toIntOrNull() ?: return null
        if (month !in 1..12) {
            return null
        }
        return "nf_${code.uppercase()}"
    }

    private fun formatCnStock(code: String): String {
        return if (CnExchangeSymbol.isShanghaiStock(code)) "sh$code" else "sz$code"
    }

    private fun formatCnFund(code: String): String {
        return if (CnExchangeSymbol.isShanghaiFund(code)) "sh$code" else "sz$code"
    }

    private fun formatBond(code: String): String {
        return if (CnExchangeSymbol.isShanghaiBond(code)) {
            "sh$code"
        } else {
            "sz$code"
        }
    }

    private fun formatIndex(code: String): String? {
        if (code.all { it.isDigit() }) {
            return if (CnExchangeSymbol.isShanghaiIndex(code)) "sh$code" else "sz$code"
        }
        return INTERNATIONAL_INDEX_MAP[code.uppercase()]
    }

    private val INTERNATIONAL_INDEX_MAP = mapOf(
        "NDX" to "ndx",
        "SPX" to "inx",
        "DJIA" to "dji",
        "IXIC" to "ixic",
        "HSI" to "hkHSI",
        "HSCEI" to "hkHSCEI",
    )
}
