package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Request body for recording a manual portfolio correction.
 *
 * @author RollW
 */
data class ManualCorrectionRequest(
    val eventDate: LocalDate,
    val cashAmount: BigDecimal? = null,
    val cashCurrency: String? = null,
    val quantityDelta: BigDecimal? = null,
) {
    fun cash(): Money? {
        val amount = cashAmount
        val currency = cashCurrency
        if (amount == null && currency == null) {
            return null
        }
        if (amount == null || currency == null) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_PORTFOLIO_EVENT)
        }
        return Money.of(amount, currency)
    }
}
