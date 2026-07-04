package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

/**
 * Correction payload for an instrument event.
 *
 * @author RollW
 */
data class InstrumentCorrectionPayload(
    override val type: InstrumentEventType = InstrumentEventType.CORRECTION,
    val cash: Money? = null,
    val split: SplitPayload? = null,
) : InstrumentEventPayload {
    override fun isValid(): Boolean {
        if (cash == null && split == null) {
            return false
        }
        return split?.isValid() ?: true
    }

    override fun portfolioImpacts(quantity: BigDecimal): List<PortfolioEventPayload> {
        val cashImpact = cash?.times(quantity)?.takeUnless { it.isZero() }
        val quantityDelta = split?.quantityChange(quantity)
            ?.takeUnless { it.signum() == 0 }
        if (cashImpact == null && quantityDelta == null) {
            return emptyList()
        }
        return listOf(CorrectionPayload(cash = cashImpact, quantityDelta = quantityDelta))
    }
}
