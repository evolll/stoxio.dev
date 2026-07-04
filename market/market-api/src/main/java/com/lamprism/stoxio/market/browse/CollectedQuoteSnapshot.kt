package com.lamprism.stoxio.market.browse

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Stored quote snapshot exposed through the admin browsing boundary.
 *
 * @author RollW
 */
data class CollectedQuoteSnapshot(
    val code: String,
    val tradeDate: LocalDate,
    val last: BigDecimal,
    val changePercent: Double,
    val currency: String?,
)
