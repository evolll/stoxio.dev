package com.lamprism.stoxio.agent.tools.portfolio

import java.math.BigDecimal

/**
 * Tool result describing one user trade record.
 *
 * @author RollW
 */
data class TradeBrief(
    val id: String,
    val instrumentId: String,
    val direction: String,
    val status: String,
    val amount: String,
    val quantity: BigDecimal?,
    val price: String?,
    val priceSource: String?,
    val tradedAt: String,
)
