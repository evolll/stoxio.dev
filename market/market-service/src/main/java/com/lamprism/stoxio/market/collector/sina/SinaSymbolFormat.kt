package com.lamprism.stoxio.market.collector.sina

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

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
        InstrumentType.ETF -> formatCnStock(code)
        InstrumentType.BOND -> formatCnStock(code)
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
        return if (isShanghai(code)) "sh$code" else "sz$code"
    }

    private fun formatIndex(code: String): String? {
        if (code.all { it.isDigit() }) {
            return if (isShanghai(code)) "sh$code" else "sz$code"
        }
        return INTERNATIONAL_INDEX_MAP[code.uppercase()]
    }

    private fun isShanghai(code: String): Boolean {
        return code.startsWith("6") ||
                code.startsWith("9") ||
                code.startsWith("5") ||
                code.startsWith("000") ||
                code.startsWith("880")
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
