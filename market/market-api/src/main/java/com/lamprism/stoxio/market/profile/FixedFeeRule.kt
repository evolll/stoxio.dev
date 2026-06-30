package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.common.Money

/**
 * Flat fee rule.
 *
 * @author RollW
 */
data class FixedFeeRule(
    override val type: InstrumentFeeType,
    val fixedAmount: Money,
) : InstrumentFeeRule
