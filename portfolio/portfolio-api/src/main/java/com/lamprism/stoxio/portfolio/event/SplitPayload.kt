package com.lamprism.stoxio.portfolio.event

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Split ratio payload for an instrument event.
 *
 * @author RollW
 */
data class SplitPayload(
    override val type: InstrumentEventType,
    val numerator: BigDecimal,
    val denominator: BigDecimal,
) : InstrumentEventPayload {
    override fun isValid(): Boolean {
        return numerator > BigDecimal.ZERO && denominator > BigDecimal.ZERO
    }

    override fun portfolioImpacts(quantity: BigDecimal): List<PortfolioEventPayload> {
        val delta = quantityChange(quantity)
        if (delta.signum() == 0) {
            return emptyList()
        }
        return listOf(QuantityAdjustmentPayload(quantityDelta = delta))
    }

    fun quantityChange(quantity: BigDecimal): BigDecimal {
        val factor = numerator.divide(denominator, CALC_SCALE, RoundingMode.HALF_UP)
        return quantity.multiply(factor.subtract(BigDecimal.ONE))
    }

    companion object {
        private const val CALC_SCALE = 10
    }
}
