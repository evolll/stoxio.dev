package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.FixedFeeRule
import com.lamprism.stoxio.market.profile.InstrumentFeeRule
import java.math.BigDecimal
import org.springframework.stereotype.Component

/**
 * Estimates flat fee rules.
 *
 * @author RollW
 */
@Component
class FixedFeeRuleEstimator : InstrumentFeeRuleEstimator {
    override fun supports(rule: InstrumentFeeRule): Boolean = rule is FixedFeeRule

    override fun estimate(rule: InstrumentFeeRule, tradeAmount: Money): BigDecimal? {
        val fixedRule = rule as? FixedFeeRule ?: return null
        if (fixedRule.fixedAmount.currency != tradeAmount.currency) {
            return null
        }
        return fixedRule.fixedAmount.amount
    }
}
