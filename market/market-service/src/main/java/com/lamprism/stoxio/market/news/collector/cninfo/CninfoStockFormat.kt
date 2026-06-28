package com.lamprism.stoxio.market.news.collector.cninfo

/**
 * Formats A-share stock identifiers for CNINFO disclosure search.
 *
 * @author RollW
 */
object CninfoStockFormat {

    fun stockParameter(code: String): String? {
        val normalized = code.trim()
        if (normalized.length != STOCK_CODE_LENGTH || normalized.any { !it.isDigit() }) {
            return null
        }
        val orgPrefix = orgPrefix(normalized) ?: return null
        return "$normalized,$orgPrefix${normalized.padStart(ORG_CODE_LENGTH, '0')}"
    }

    private fun orgPrefix(code: String): String? {
        return when (code.first()) {
            '0', '2', '3' -> "gssz"
            '6' -> "gssh"
            else -> null
        }
    }

    private const val STOCK_CODE_LENGTH = 6
    private const val ORG_CODE_LENGTH = 7
}
