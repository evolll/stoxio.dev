package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money

/**
 * Cash adjustment payload for a user portfolio event.
 *
 * @author RollW
 */
data class CashAdjustmentPayload(
    override val type: PortfolioEventType = PortfolioEventType.CASH_ADJUSTMENT,
    val cash: Money,
) : PortfolioEventPayload
