package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

/**
 * Correction payload for a user portfolio event.
 *
 * @author RollW
 */
data class CorrectionPayload(
    override val type: PortfolioEventType = PortfolioEventType.CORRECTION,
    val cash: Money? = null,
    val quantityDelta: BigDecimal? = null,
) : PortfolioEventPayload {
    override fun isValid(): Boolean {
        return cashAdjustments().any { !it.isZero() } || quantityChange().compareTo(BigDecimal.ZERO) != 0
    }

    override fun cashAdjustments(): List<Money> {
        return cash?.let { listOf(it) } ?: emptyList()
    }

    override fun quantityChange(): BigDecimal {
        return quantityDelta ?: BigDecimal.ZERO
    }
}
