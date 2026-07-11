package com.lamprism.stoxio.market.technical

import com.lamprism.stoxio.common.Money

/**
 * MACD values calculated with the fixed 12, 26, 9 policy.
 *
 * @author RollW
 */
data class Macd(
    val line: Money,
    val signal: Money,
    val histogram: Money,
)
