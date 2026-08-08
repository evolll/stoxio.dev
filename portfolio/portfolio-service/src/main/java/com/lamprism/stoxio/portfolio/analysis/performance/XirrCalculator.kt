package com.lamprism.stoxio.portfolio.analysis.performance

import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * Finds all XIRR roots in a broad log-rate interval with deterministic bracketing and bisection.
 *
 * @author RollW
 */
class XirrCalculator {

    fun calculate(cashFlows: List<DatedCashFlow>): MoneyWeightedReturn {
        val normalized = normalize(cashFlows)
        if (normalized == null) {
            return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INVALID_INPUT)
        }
        if (normalized.size < 2) {
            return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INSUFFICIENT_CASH_FLOWS)
        }
        if (normalized.none { flow -> flow.amount < 0.0 } || normalized.none { flow -> flow.amount > 0.0 }) {
            return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INSUFFICIENT_CASH_FLOWS)
        }
        val roots = roots(normalized)
        return when (roots.size) {
            0 -> MoneyWeightedReturn(status = MoneyWeightedReturnStatus.NO_SOLUTION)
            1 -> MoneyWeightedReturn(value = exp(roots.single()) - 1.0, status = MoneyWeightedReturnStatus.AVAILABLE)
            else -> MoneyWeightedReturn(status = MoneyWeightedReturnStatus.MULTIPLE_SOLUTIONS)
        }
    }

    private fun normalize(cashFlows: List<DatedCashFlow>): List<DatedCashFlow>? {
        if (cashFlows.any { flow -> !flow.amount.isFinite() }) {
            return null
        }
        return cashFlows
            .groupBy(DatedCashFlow::date)
            .map { (date, flows) -> DatedCashFlow(date, flows.sumOf(DatedCashFlow::amount)) }
            .filter { flow -> abs(flow.amount) > CASH_FLOW_TOLERANCE }
            .sortedBy(DatedCashFlow::date)
    }

    private fun roots(cashFlows: List<DatedCashFlow>): List<Double> {
        val roots = ArrayList<Double>()
        var left = MINIMUM_LOG_RATE
        var leftValue = netPresentValue(cashFlows, left)
        for (index in 1..SCAN_INTERVALS) {
            val right = MINIMUM_LOG_RATE +
                    (MAXIMUM_LOG_RATE - MINIMUM_LOG_RATE) * index.toDouble() / SCAN_INTERVALS
            val rightValue = netPresentValue(cashFlows, right)
            if (leftValue.isFinite() && abs(leftValue) <= NPV_TOLERANCE) {
                addDistinctRoot(roots, left)
            }
            if (leftValue.isFinite() && rightValue.isFinite() && leftValue * rightValue < 0.0) {
                addDistinctRoot(roots, bisect(cashFlows, left, right, leftValue))
            }
            left = right
            leftValue = rightValue
        }
        if (leftValue.isFinite() && abs(leftValue) <= NPV_TOLERANCE) {
            addDistinctRoot(roots, left)
        }
        return roots
    }

    private fun bisect(
        cashFlows: List<DatedCashFlow>,
        initialLeft: Double,
        initialRight: Double,
        initialLeftValue: Double,
    ): Double {
        var left = initialLeft
        var right = initialRight
        var leftValue = initialLeftValue
        repeat(BISECTION_ITERATIONS) {
            val midpoint = (left + right) / 2.0
            val midpointValue = netPresentValue(cashFlows, midpoint)
            if (abs(midpointValue) <= NPV_TOLERANCE || right - left <= LOG_RATE_TOLERANCE) {
                return midpoint
            }
            if (leftValue * midpointValue <= 0.0) {
                right = midpoint
            } else {
                left = midpoint
                leftValue = midpointValue
            }
        }
        return (left + right) / 2.0
    }

    private fun netPresentValue(cashFlows: List<DatedCashFlow>, logRate: Double): Double {
        val firstDate = cashFlows.first().date
        var value = 0.0
        for (cashFlow in cashFlows) {
            val years = ChronoUnit.DAYS.between(firstDate, cashFlow.date).toDouble() / DAYS_PER_YEAR
            val exponent = (-logRate * years).coerceIn(MINIMUM_EXPONENT, MAXIMUM_EXPONENT)
            value += cashFlow.amount * exp(exponent)
        }
        return value
    }

    private fun addDistinctRoot(roots: MutableList<Double>, root: Double) {
        if (roots.none { existing -> abs(existing - root) <= ROOT_DEDUPLICATION_TOLERANCE }) {
            roots.add(root)
        }
    }

    companion object {
        private const val SCAN_INTERVALS = 512
        private const val BISECTION_ITERATIONS = 100
        private const val DAYS_PER_YEAR = 365.0
        private const val CASH_FLOW_TOLERANCE = 1.0e-10
        private const val NPV_TOLERANCE = 1.0e-8
        private const val LOG_RATE_TOLERANCE = 1.0e-12
        private const val ROOT_DEDUPLICATION_TOLERANCE = 1.0e-7
        private const val MINIMUM_EXPONENT = -700.0
        private const val MAXIMUM_EXPONENT = 700.0
        private val MINIMUM_LOG_RATE = ln(0.0001)
        private val MAXIMUM_LOG_RATE = ln(1_000_001.0)
    }
}
