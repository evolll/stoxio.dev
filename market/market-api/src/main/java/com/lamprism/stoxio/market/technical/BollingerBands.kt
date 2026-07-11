package com.lamprism.stoxio.market.technical

import com.lamprism.stoxio.common.Money

/**
 * Bollinger Bands calculated with the fixed 20, 2 policy.
 *
 * @author RollW
 */
data class BollingerBands(
    val upper: Money,
    val middle: Money,
    val lower: Money,
)
