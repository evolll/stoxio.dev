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
) : PortfolioEventPayload
