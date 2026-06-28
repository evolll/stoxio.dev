package com.lamprism.stoxio.agent.tools.portfolio

import java.math.BigDecimal

/**
 * @author RollW
 */
data class TradeResult(
    val tradeId: String,
    val instrumentId: String,
    val quantity: BigDecimal,
    val status: String,
    val message: String,
)
