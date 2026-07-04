package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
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
class TradeFeeScheduleEstimatorImpl(
    private val ruleEstimators: List<InstrumentFeeRuleEstimator>,
) : TradeFeeScheduleEstimator {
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
            val amount = ruleEstimators
                .firstOrNull { it.supports(rule) }
                ?.estimate(rule, tradeAmount)
                ?: continue
            if (amount > BigDecimal.ZERO) {
                lines.add(EstimatedLine(feeType, amount))
                matchedTypes.add(feeType)
            }
        }
        return lines
    }

    private fun feeTypeOf(type: InstrumentFeeType): FeeType {
        return runCatching { FeeType.valueOf(type.name) }.getOrDefault(FeeType.OTHER)
    }

    companion object {
        private const val RATIO_SCALE = 12
    }

    private data class EstimatedLine(
        val type: FeeType,
        val amount: BigDecimal,
    )
}
