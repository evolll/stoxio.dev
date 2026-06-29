package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Request body for recording a cash adjustment on a portfolio instrument.
 *
 * @author RollW
 */
data class CashAdjustmentRequest(
    val eventDate: LocalDate,
    val amount: BigDecimal,
    val currency: String,
) {
    fun money(): Money {
        return Money.of(amount, currency)
    }
}
