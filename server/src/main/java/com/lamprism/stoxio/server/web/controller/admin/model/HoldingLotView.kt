package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.portfolio.holding.HoldingLot
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Admin projection of one active holding lot.
 *
 * @author RollW
 */
data class HoldingLotView(
    val instrumentId: String,
    val acquiredDate: LocalDate,
    val quantity: BigDecimal,
    val costPrice: BigDecimal,
    val currency: String,
) {
    companion object {
        @JvmStatic
        fun from(lot: HoldingLot): HoldingLotView = HoldingLotView(
            instrumentId = lot.instrumentId.canonical,
            acquiredDate = lot.acquiredDate,
            quantity = lot.quantity,
            costPrice = lot.costPrice,
            currency = lot.currency,
        )
    }
}
