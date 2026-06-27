package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.portfolio.holding.Holding
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Admin projection of one holding lot. The canonical [instrumentId] is surfaced as a string.
 *
 * @author RollW
 */
data class HoldingView(
    val instrumentId: String,
    val quantity: BigDecimal,
    val costPrice: BigDecimal,
    val currency: String,
    val buyDate: LocalDate,
) {
    companion object {
        @JvmStatic
        fun from(holding: Holding): HoldingView = HoldingView(
            instrumentId = holding.instrumentId.toString(),
            quantity = holding.quantity,
            costPrice = holding.costPrice,
            currency = holding.currency,
            buyDate = holding.buyDate,
        )
    }
}
