package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.common.Money

/**
 * Buy-side status when only large orders are limited.
 *
 * @author RollW
 */
data class BuyLargeLimitedStatus(
    val maxBuyAmount: Money,
) : BuyStatus
