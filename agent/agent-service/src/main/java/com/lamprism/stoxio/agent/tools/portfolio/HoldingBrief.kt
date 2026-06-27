package com.lamprism.stoxio.agent.tools.portfolio

import com.lamprism.stoxio.portfolio.analysis.PortfolioPositionPricingStatus

/**
 * @author RollW
 */
data class HoldingBrief(
    val instrumentId: String,
    val name: String,
    val quantity: Double,
    val costPrice: String,
    val pricingStatus: PortfolioPositionPricingStatus,
    val currentPrice: String,
    val changePercent: Double,
    val profitLossPercent: Double,
)
