package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

/**
 * Fee rule applied to a monetary amount tier.
 *
 * @author RollW
 */
data class ByAmountFeeRule(
    override val type: InstrumentFeeType,
    val rate: BigDecimal,
    val minFeeAmount: Money? = null,
    val maxFeeAmount: Money? = null,
    val minApplicableAmount: Money? = null,
    val maxApplicableAmount: Money? = null,
) : InstrumentFeeRule
