package com.lamprism.stoxio.agent.tools.portfolio

/**
 * @author RollW
 */
data class HoldingBrief(
    val instrumentId: String,
    val name: String,
    val quantity: Double,
    val costPrice: String,
    val currentPrice: String,
    val changePercent: Double,
    val profitLossPercent: Double,
)
