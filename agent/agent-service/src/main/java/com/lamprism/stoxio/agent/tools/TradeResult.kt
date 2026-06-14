package com.lamprism.stoxio.agent.tools

import java.math.BigDecimal

/**
 * @author RollW
 */
data class TradeResult(
    val instrumentId: String,
    val quantity: BigDecimal,
    val message: String,
)
