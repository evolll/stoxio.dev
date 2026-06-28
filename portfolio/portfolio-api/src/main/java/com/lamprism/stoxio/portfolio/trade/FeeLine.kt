package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money

/**
 * One fee or tax line in a trade fee detail.
 *
 * @author RollW
 */
data class FeeLine(
    val type: FeeType,
    val amount: Money
)
