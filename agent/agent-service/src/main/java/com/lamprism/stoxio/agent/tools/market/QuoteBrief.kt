package com.lamprism.stoxio.agent.tools.market

/**
 * @author RollW
 */
data class QuoteBrief(
    val instrumentId: String,
    val name: String,
    val last: String,
    val changePercent: Double,
)
