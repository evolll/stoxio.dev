package com.lamprism.stoxio.market.quote.collector.yahoo

import com.lamprism.stoxio.market.Region

/**
 * Yahoo Finance symbol mapping for low-priority domestic-market fallback.
 *
 * @author RollW
 */
object YahooFallbackSymbolFormat {

    fun format(code: String, region: Region): String? {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        return when (region) {
            Region.CN -> formatCn(trimmed)
            Region.HK -> "${trimmed.padStart(HK_CODE_LENGTH, '0')}.HK"
            else -> null
        }
    }

    private fun formatCn(code: String): String? {
        return when {
            code.startsWith("6") || code.startsWith("9") || code.startsWith("5") -> "$code.SS"
            code.startsWith("0") ||
                    code.startsWith("1") ||
                    code.startsWith("2") ||
                    code.startsWith("3") -> "$code.SZ"

            code.startsWith("4") || code.startsWith("8") -> "$code.BJ"
            else -> null
        }
    }

    private const val HK_CODE_LENGTH = 4
}
