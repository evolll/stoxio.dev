package com.lamprism.stoxio.market.board.collector

import java.math.BigDecimal

/**
 * One board's daily close value from an upstream source or a local estimate.
 *
 * @author RollW
 */
data class BoardDailyClose(
    val closeValue: BigDecimal,
    val changePercent: Double,
    val currency: String,
    val quality: String,
    val coverage: Double? = null,
)
