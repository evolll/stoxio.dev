package com.lamprism.stoxio.agent.tools.market

/**
 * One current quote with explicit identity, native-currency price, and observation time.
 *
 * @author RollW
 */
data class QuoteSnapshot(
    val instrumentId: String,
    val name: String,
    val last: String,
    val changePercent: Double,
    val observedAt: String,
)
