package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.portfolio.holding.Holding
import java.math.BigDecimal

/**
 * Admin projection of one holding snapshot. The canonical [instrumentId] is surfaced as a string.
 *
 * @author RollW
 */
data class HoldingView(
    val instrumentId: String,
    val quantity: BigDecimal,
    val costPrice: BigDecimal,
    val currency: String,
) {
    companion object {
        @JvmStatic
        fun from(holding: Holding): HoldingView = HoldingView(
            instrumentId = holding.instrumentId.toString(),
            quantity = holding.quantity,
            costPrice = holding.costPrice,
            currency = holding.currency,
        )
    }
}
