package com.lamprism.stoxio.portfolio.holding

import java.math.BigDecimal

/**
 * Active holding lot read model used outside the holding persistence boundary.
 *
 * @author RollW
 */
data class HoldingLot(
    val instrumentId: String,
    val quantity: BigDecimal,
    val costPrice: BigDecimal,
    val currency: String,
)
