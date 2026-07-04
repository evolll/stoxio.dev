package com.lamprism.stoxio.market.quote.collector.stooq

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * Maps a unified instrument code to the symbol Stooq expects.
 *
 * Stooq suffixes US tickers with `.us` (for example `aapl.us`) and serves them lower-cased. Only US
 * stocks and ETFs are mapped here; Stooq has no useful free crypto or A-share daily history for this
 * platform, so other types return null and the collector advertises no support for them.
 *
 * @author RollW
 */
object StooqSymbolFormat {

    fun format(code: String, type: InstrumentType, region: Region): String? {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        return when {
            type == InstrumentType.STOCK && region == Region.US -> "${trimmed.lowercase()}.us"
            type == InstrumentType.ETF && region == Region.US -> "${trimmed.lowercase()}.us"
            else -> null
        }
    }
}
