package com.lamprism.stoxio.portfolio.event

import java.math.BigDecimal

/**
 * Quantity adjustment payload for a user portfolio event.
 *
 * @author RollW
 */
data class QuantityAdjustmentPayload(
    override val type: PortfolioEventType = PortfolioEventType.QUANTITY_ADJUSTMENT,
    val quantityDelta: BigDecimal,
) : PortfolioEventPayload
