package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.ByAmountFeeRule
import com.lamprism.stoxio.market.profile.InstrumentFeeRule
import java.math.BigDecimal
import org.springframework.stereotype.Component

/**
 * Estimates amount-tiered fee rules.
 *
 * @author RollW
 */
@Component
class ByAmountFeeRuleEstimator : InstrumentFeeRuleEstimator {
    override fun supports(rule: InstrumentFeeRule): Boolean = rule is ByAmountFeeRule

    override fun estimate(rule: InstrumentFeeRule, tradeAmount: Money): BigDecimal? {
        val amountRule = rule as? ByAmountFeeRule ?: return null
        if (!matchesMinimumAmount(amountRule, tradeAmount) || !matchesMaximumAmount(amountRule, tradeAmount)) {
            return null
        }
        return clamp(tradeAmount.amount.multiply(amountRule.rate), amountRule.minFeeAmount, amountRule.maxFeeAmount)
    }

    private fun matchesMinimumAmount(rule: ByAmountFeeRule, tradeAmount: Money): Boolean {
        val minimum = rule.minApplicableAmount ?: return true
        return minimum.currency == tradeAmount.currency && tradeAmount.amount >= minimum.amount
    }

    private fun matchesMaximumAmount(rule: ByAmountFeeRule, tradeAmount: Money): Boolean {
        val maximum = rule.maxApplicableAmount ?: return true
        return maximum.currency == tradeAmount.currency && tradeAmount.amount < maximum.amount
    }

    private fun clamp(amount: BigDecimal, minimum: Money?, maximum: Money?): BigDecimal {
        var clamped = amount
        if (minimum != null && clamped < minimum.amount) {
            clamped = minimum.amount
        }
        if (maximum != null && clamped > maximum.amount) {
            clamped = maximum.amount
        }
        return clamped
    }
}
