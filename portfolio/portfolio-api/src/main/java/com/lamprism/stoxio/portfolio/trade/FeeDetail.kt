package com.lamprism.stoxio.portfolio.trade

/**
 * Structured fee and tax detail stored with a trade.
 *
 * @author RollW
 */
data class FeeDetail(
    val lines: List<FeeLine> = emptyList(),
)
