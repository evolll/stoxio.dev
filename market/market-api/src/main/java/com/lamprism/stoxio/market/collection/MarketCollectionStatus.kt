package com.lamprism.stoxio.market.collection

import java.time.Instant
import java.time.LocalDate

/**
 * Aggregate status of collected market data.
 *
 * @author RollW
 */
data class MarketCollectionStatus(
    val quoteCount: Long,
    val newsCount: Long,
    val lastQuoteTime: Instant?,
    val lastNewsTime: Instant?,
    val lastMacroTime: LocalDate?,
)
