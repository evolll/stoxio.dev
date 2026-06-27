package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.holding.Holding
import java.math.BigDecimal

/**
 * @author RollW
 */
data class HoldingView(
    val instrumentId: String,
    val quantity: BigDecimal,
    val costPrice: Money,
) {
    companion object {

        @JvmStatic
        fun from(holding: Holding): HoldingView = HoldingView(
            instrumentId = holding.instrumentId.canonical,
            quantity = holding.quantity,
            costPrice = Money.of(holding.costPrice, holding.currency),
        )
    }
}
