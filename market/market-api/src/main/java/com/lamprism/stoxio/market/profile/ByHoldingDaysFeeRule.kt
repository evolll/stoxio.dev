package com.lamprism.stoxio.market.profile

import java.math.BigDecimal

/**
 * Fee rule applied to a holding-period tier.
 *
 * @author RollW
 */
data class ByHoldingDaysFeeRule(
    override val type: InstrumentFeeType,
    val rate: BigDecimal,
    val minHoldingDays: Int? = null,
    val maxHoldingDays: Int? = null,
) : InstrumentFeeRule
