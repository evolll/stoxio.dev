package com.lamprism.stoxio.market.collector.forex.sina

/**
 * Formats Stoxio forex pair codes into Sina Finance forex symbols.
 *
 * @author RollW
 */
object SinaForexSymbolFormat {

    fun format(code: String): String? {
        val normalized = normalize(code) ?: return null
        return "fx_s${normalized.lowercase()}"
    }

    private fun normalize(code: String): String? {
        val upper = code.trim().uppercase()
        if (upper.length < MIN_PAIR_LENGTH) {
            return null
        }
        if (upper.endsWith(CNYC_SUFFIX)) {
            return upper.substring(0, upper.length - CNYC_SUFFIX.length) + CNY_SUFFIX
        }
        return upper
    }

    private const val MIN_PAIR_LENGTH = 6
    private const val CNYC_SUFFIX = "CNYC"
    private const val CNY_SUFFIX = "CNY"
}
