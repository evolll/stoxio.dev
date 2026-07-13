package com.lamprism.stoxio.portfolio.event.ledger

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Quantity delta applied on a market-local portfolio date.
 *
 * @author RollW
 */
data class QuantityAction(
    val date: LocalDate,
    val priority: Int,
    val quantityDelta: BigDecimal,
)
