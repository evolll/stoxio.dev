package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.holding.HoldingLot
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Current-user view of one active holding lot.
 *
 * @author RollW
 */
data class HoldingLotView(
    val instrumentId: String,
    val acquiredDate: LocalDate,
    val quantity: BigDecimal,
    val costPrice: Money,
) {
    companion object {

        @JvmStatic
        fun from(lot: HoldingLot): HoldingLotView = HoldingLotView(
            instrumentId = lot.instrumentId.canonical,
            acquiredDate = lot.acquiredDate,
            quantity = lot.quantity,
            costPrice = Money.of(lot.costPrice, lot.currency),
        )
    }
}
