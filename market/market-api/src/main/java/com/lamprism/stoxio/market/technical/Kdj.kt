package com.lamprism.stoxio.market.technical

/**
 * KDJ values calculated with the fixed 9, 3, 3 policy.
 *
 * @author RollW
 */
data class Kdj(
    val k: Double,
    val d: Double,
    val j: Double,
)
