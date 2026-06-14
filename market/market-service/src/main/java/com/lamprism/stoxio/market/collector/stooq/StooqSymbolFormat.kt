package com.lamprism.stoxio.market.collector.stooq

import com.lamprism.stoxio.market.InstrumentType

/**
 * Maps a unified instrument code to the symbol Stooq expects.
 *
 * Stooq suffixes US tickers with `.us` (for example `aapl.us`) and serves them lower-cased. Only US
 * stocks are mapped here; Stooq has no useful free crypto or A-share daily history for this platform,
 * so other types return null and the collector advertises no support for them.
 *
 * @author RollW
 */
object StooqSymbolFormat {

    fun format(code: String, type: InstrumentType): String? {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        return when (type) {
            InstrumentType.STOCK_US -> "${trimmed.lowercase()}.us"
            else -> null
        }
    }
}
