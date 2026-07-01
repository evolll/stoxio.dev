package com.lamprism.stoxio.market.profile

import java.math.BigDecimal

/**
 * Recurring annual fee rate such as fund management or custody fee.
 *
 * @author RollW
 */
data class AnnualRateFeeRule(
    override val type: InstrumentFeeType,
    val rate: BigDecimal,
) : InstrumentFeeRule
