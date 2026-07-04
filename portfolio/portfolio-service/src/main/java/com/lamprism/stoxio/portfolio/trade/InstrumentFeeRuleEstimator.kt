package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.InstrumentFeeRule
import java.math.BigDecimal

/**
 * Estimates a fee rule for a trade amount.
 *
 * @author RollW
 */
interface InstrumentFeeRuleEstimator {
    fun supports(rule: InstrumentFeeRule): Boolean

    fun estimate(rule: InstrumentFeeRule, tradeAmount: Money): BigDecimal?
}
