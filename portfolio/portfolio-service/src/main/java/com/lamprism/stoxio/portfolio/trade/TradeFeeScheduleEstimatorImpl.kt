package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.ByAmountFeeRule
import com.lamprism.stoxio.market.profile.FixedFeeRule
import com.lamprism.stoxio.market.profile.InstrumentFeeRule
import com.lamprism.stoxio.market.profile.InstrumentFeeSchedule
import com.lamprism.stoxio.market.profile.InstrumentFeeType
import java.math.BigDecimal
import java.math.RoundingMode
import org.springframework.stereotype.Service

/**
 * Estimates a fee split from an instrument fee schedule.
 *
 * @author RollW
 */
@Service
class TradeFeeScheduleEstimatorImpl : TradeFeeScheduleEstimator {
    override fun split(totalFee: Money, tradeAmount: Money, schedule: InstrumentFeeSchedule): List<FeeLine> {
        if (totalFee.currency != tradeAmount.currency || totalFee.currency != schedule.currency) {
            return emptyList()
        }
        val estimatedLines = estimateLines(tradeAmount, schedule)
        if (estimatedLines.isEmpty()) {
            return emptyList()
        }
        val estimatedTotal = estimatedLines.fold(BigDecimal.ZERO) { sum, line -> sum.add(line.amount) }
        if (estimatedTotal <= BigDecimal.ZERO) {
            return emptyList()
        }
        val ratio = totalFee.amount.divide(estimatedTotal, RATIO_SCALE, RoundingMode.HALF_UP)
        return estimatedLines
            .map { line -> FeeLine(line.type, Money.of(line.amount.multiply(ratio), totalFee.currency)) }
            .filter { line -> line.amount.amount > BigDecimal.ZERO }
    }

    private fun estimateLines(tradeAmount: Money, schedule: InstrumentFeeSchedule): List<EstimatedLine> {
        val lines = mutableListOf<EstimatedLine>()
        val matchedTypes = mutableSetOf<FeeType>()
        for (rule in schedule.rules) {
            val feeType = feeTypeOf(rule.type)
            if (matchedTypes.contains(feeType)) {
                continue
            }
            val amount = estimate(rule, tradeAmount) ?: continue
            if (amount > BigDecimal.ZERO) {
                lines.add(EstimatedLine(feeType, amount))
                matchedTypes.add(feeType)
            }
        }
        return lines
    }

    private fun estimate(rule: InstrumentFeeRule, tradeAmount: Money): BigDecimal? {
        return when (rule) {
            is ByAmountFeeRule -> estimateByAmount(rule, tradeAmount)
            is FixedFeeRule -> estimateFixed(rule)
            else -> null
        }
    }

    private fun estimateByAmount(rule: ByAmountFeeRule, tradeAmount: Money): BigDecimal? {
        if (!matchesMinimumAmount(rule, tradeAmount) || !matchesMaximumAmount(rule, tradeAmount)) {
            return null
        }
        return clamp(tradeAmount.amount.multiply(rule.rate), rule.minFeeAmount, rule.maxFeeAmount)
    }

    private fun estimateFixed(rule: FixedFeeRule): BigDecimal {
        return rule.fixedAmount.amount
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

    private fun feeTypeOf(type: InstrumentFeeType): FeeType {
        return when (type) {
            InstrumentFeeType.TOTAL -> FeeType.TOTAL
            InstrumentFeeType.COMMISSION -> FeeType.COMMISSION
            InstrumentFeeType.STAMP_DUTY -> FeeType.STAMP_DUTY
            InstrumentFeeType.TRANSFER_FEE -> FeeType.TRANSFER_FEE
            InstrumentFeeType.PLATFORM_FEE -> FeeType.PLATFORM_FEE
            InstrumentFeeType.SUBSCRIPTION_FEE -> FeeType.SUBSCRIPTION_FEE
            InstrumentFeeType.REDEMPTION_FEE -> FeeType.REDEMPTION_FEE
            InstrumentFeeType.MANAGEMENT_FEE -> FeeType.MANAGEMENT_FEE
            InstrumentFeeType.CUSTODY_FEE -> FeeType.CUSTODY_FEE
            InstrumentFeeType.SALES_SERVICE_FEE -> FeeType.SALES_SERVICE_FEE
            InstrumentFeeType.TAX -> FeeType.TAX
            InstrumentFeeType.OTHER -> FeeType.OTHER
        }
    }

    companion object {
        private const val RATIO_SCALE = 12
    }

    private data class EstimatedLine(
        val type: FeeType,
        val amount: BigDecimal,
    )
}
