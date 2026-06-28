package com.lamprism.stoxio.portfolio.holding

import java.math.BigDecimal

/**
 * Current holding snapshot read model used outside the holding persistence boundary.
 *
 * @author RollW
 */
data class HoldingSnapshot(
    val instrumentId: String,
    val quantity: BigDecimal,
    val costPrice: BigDecimal,
    val currency: String,
)
