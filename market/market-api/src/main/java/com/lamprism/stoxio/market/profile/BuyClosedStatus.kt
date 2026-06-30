package com.lamprism.stoxio.market.profile

/**
 * Buy-side status when buying is closed.
 *
 * @author RollW
 */
data class BuyClosedStatus(
    val reason: ClosedReason? = null,
) : BuyStatus
