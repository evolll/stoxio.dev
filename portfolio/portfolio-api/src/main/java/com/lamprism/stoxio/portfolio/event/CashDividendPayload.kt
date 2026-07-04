package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

/**
 * Per-unit cash dividend payload for an instrument event.
 *
 * @author RollW
 */
data class CashDividendPayload(
    override val type: InstrumentEventType = InstrumentEventType.CASH_DIVIDEND,
    val cash: Money,
) : InstrumentEventPayload {
    override fun isValid(): Boolean = cash.isPositive()

    override fun portfolioImpacts(quantity: BigDecimal): List<PortfolioEventPayload> {
        val totalCash = cash.times(quantity)
        if (totalCash.isZero()) {
            return emptyList()
        }
        return listOf(CashAdjustmentPayload(cash = totalCash))
    }
}
