package com.lamprism.stoxio.market.quote.collector.yahoo

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * Maps a unified instrument code to the symbol Yahoo Finance expects, and back again.
 *
 * Yahoo uses suffix and prefix conventions that differ from the bare upstream codes stored elsewhere
 * in the platform: cryptocurrencies are quoted against USD as `BTC-USD`, and indices carry a caret
 * prefix such as `^GSPC`. US stock tickers pass through unchanged. A null result means Yahoo has no
 * mapping for the instrument, so the collector advertises no support rather than sending a request
 * that would 404.
 *
 * @author RollW
 */
object YahooSymbolFormat {

    /**
     * Returns the Yahoo symbol for [code] of the given [type] in [region], or null when Yahoo cannot
     * serve it. US stocks and ETFs pass through as plain tickers; non-US exchange symbols return null.
     */
    fun format(code: String, type: InstrumentType, region: Region): String? {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        return when (type) {
            InstrumentType.STOCK -> if (region == Region.US) trimmed.uppercase() else null
            InstrumentType.ETF -> if (region == Region.US) trimmed.uppercase() else null
            InstrumentType.CRYPTO -> formatCrypto(trimmed)
            InstrumentType.INDEX -> formatIndex(trimmed)
            else -> null
        }
    }

    /**
     * Crypto codes are quoted against USD. A code that already carries a quote currency (contains a
     * dash) is kept verbatim; a bare code such as "BTC" becomes "BTC-USD".
     */
    private fun formatCrypto(code: String): String {
        val upper = code.uppercase()
        return if (upper.contains('-')) upper else "$upper-USD"
    }

    /**
     * Yahoo index symbols carry a caret prefix. A code that already starts with a caret is kept; a
     * well-known alias (SPX/IXIC/DJI/...) is mapped; otherwise the caret is simply prepended.
     */
    private fun formatIndex(code: String): String {
        val upper = code.uppercase()
        if (upper.startsWith("^")) {
            return upper
        }
        return INDEX_ALIASES[upper] ?: "^$upper"
    }

    private val INDEX_ALIASES = mapOf(
        "SPX" to "^GSPC",
        "SP500" to "^GSPC",
        "NDX" to "^NDX",
        "IXIC" to "^IXIC",
        "NASDAQ" to "^IXIC",
        "DJI" to "^DJI",
        "DJIA" to "^DJI",
        "VIX" to "^VIX",
        "RUT" to "^RUT",
        "FTSE" to "^FTSE",
        "N225" to "^N225",
        "HSI" to "^HSI",
    )
}
