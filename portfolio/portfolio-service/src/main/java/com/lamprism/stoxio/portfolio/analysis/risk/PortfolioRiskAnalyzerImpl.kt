package com.lamprism.stoxio.portfolio.analysis.risk

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.analysis.PortfolioAnalyzer
import com.lamprism.stoxio.portfolio.analysis.PortfolioPositionPricingStatus
import com.lamprism.stoxio.portfolio.analysis.fx.FxConversionStatus
import com.lamprism.stoxio.portfolio.analysis.fx.PortfolioFxValuator
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlEntry
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlTimeline
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDate
import kotlin.math.sqrt
import org.springframework.stereotype.Service

/**
 * Fixed-policy portfolio risk analysis from persisted daily P/L facts.
 *
 * @author RollW
 */
@Service
class PortfolioRiskAnalyzerImpl(
    private val dailyPnlTimeline: DailyPnlTimeline,
    private val portfolioAnalyzer: PortfolioAnalyzer,
    private val fxValuator: PortfolioFxValuator,
    private val clock: Clock,
) : PortfolioRiskAnalyzer {

    override fun analyze(userId: Long, displayCurrency: String): PortfolioRiskSnapshot {
        val targetCurrency = displayCurrency.uppercase()
        val rangeEnd = LocalDate.now(clock)
        val entries = dailyPnlTimeline.entries(userId, rangeEnd.minusDays(LOOKBACK_CALENDAR_DAYS), rangeEnd)
        val assembly = assembleDays(entries, targetCurrency)
        val days = assembly.days.takeLast(LOOKBACK_EFFECTIVE_DAYS)
        if (days.size < MINIMUM_EFFECTIVE_DAYS) {
            return unavailable(
                userId,
                targetCurrency,
                days,
                assembly.skippedFxDays,
                "At least $MINIMUM_EFFECTIVE_DAYS effective days are required; ${days.size} are available.",
            )
        }
        val returns = days.map { day -> day.portfolioReturn }
        val drawdown = drawdown(days)
        val status = if (assembly.skippedFxDays > 0) PortfolioRiskStatus.FX_INCOMPLETE else PortfolioRiskStatus.AVAILABLE
        return PortfolioRiskSnapshot(
            displayCurrency = targetCurrency,
            asOf = days.last().date,
            status = status,
            warning = warningOf(assembly.skippedFxDays),
            effectiveDays = days.size,
            annualizedVolatilityPercent = annualizedVolatility(returns),
            maxDrawdownPercent = drawdown.lossPercent,
            sharpeRatio = sharpeRatio(returns),
            riskFreeRatePercent = RISK_FREE_RATE_PERCENT,
            riskFreeRateSource = RISK_FREE_RATE_SOURCE,
            contributors = concentrationContributors(userId, targetCurrency) + drawdownContributors(days, drawdown),
            correlations = correlations(days),
        )
    }

    private fun assembleDays(entries: List<DailyPnlEntry>, displayCurrency: String): DayAssembly {
        val days = mutableListOf<RiskDay>()
        var skippedFxDays = 0
        for ((date, dateEntries) in entries.groupBy { entry -> entry.date }.toSortedMap()) {
            val converted = dateEntries.map { entry -> convert(entry, displayCurrency) }
            if (converted.any { value -> value == null }) {
                skippedFxDays++
                continue
            }
            val values = converted.filterNotNull()
            val profitLoss = values.sumOf { value -> value.profitLoss }
            val closeValue = values.sumOf { value -> value.closeValue }
            val baseValue = closeValue.subtract(profitLoss)
            if (baseValue.signum() <= 0) {
                continue
            }
            val instrumentReturns = values.associate { value -> value.instrumentId to value.returnRatio }
            days.add(
                RiskDay(
                    date = date,
                    portfolioReturn = profitLoss.divide(baseValue, CALC_SCALE, RoundingMode.HALF_UP).toDouble(),
                    instrumentReturns = instrumentReturns,
                ),
            )
        }
        return DayAssembly(days, skippedFxDays)
    }

    private fun convert(entry: DailyPnlEntry, displayCurrency: String): ConvertedEntry? {
        val profitLoss = fxValuator.historical(Money.of(entry.profitLoss, entry.currency), displayCurrency, entry.date)
        val closeValue = fxValuator.historical(Money.of(entry.closeValue, entry.currency), displayCurrency, entry.date)
        if (!isComplete(profitLoss.status) || !isComplete(closeValue.status)) {
            return null
        }
        val baseValue = closeValue.target.amount.subtract(profitLoss.target.amount)
        if (baseValue.signum() <= 0) {
            return null
        }
        return ConvertedEntry(
            instrumentId = entry.instrumentId,
            profitLoss = profitLoss.target.amount,
            closeValue = closeValue.target.amount,
            returnRatio = profitLoss.target.amount.divide(baseValue, CALC_SCALE, RoundingMode.HALF_UP).toDouble(),
        )
    }

    private fun isComplete(status: FxConversionStatus): Boolean {
        return status == FxConversionStatus.CONVERTED || status == FxConversionStatus.SAME_CURRENCY
    }

    private fun annualizedVolatility(returns: List<Double>): Double {
        val average = returns.average()
        val variance = returns.sumOf { value -> (value - average) * (value - average) } / (returns.size - 1)
        return sqrt(variance) * sqrt(ANNUALIZATION_DAYS.toDouble()) * PERCENT_SCALE
    }

    private fun sharpeRatio(returns: List<Double>): Double {
        val deviation = annualizedVolatility(returns) / PERCENT_SCALE
        if (deviation == 0.0) {
            return 0.0
        }
        return returns.average() * ANNUALIZATION_DAYS / deviation
    }

    private fun drawdown(days: List<RiskDay>): Drawdown {
        var cumulative = 1.0
        var peak = 1.0
        var peakIndex = 0
        var maxLoss = 0.0
        var drawdownStart = 0
        var drawdownEnd = 0
        for ((index, day) in days.withIndex()) {
            cumulative *= 1.0 + day.portfolioReturn
            if (cumulative > peak) {
                peak = cumulative
                peakIndex = index
            }
            val loss = (cumulative / peak - 1.0) * PERCENT_SCALE
            if (loss < maxLoss) {
                maxLoss = loss
                drawdownStart = peakIndex
                drawdownEnd = index
            }
        }
        return Drawdown(maxLoss, drawdownStart, drawdownEnd)
    }

    private fun concentrationContributors(userId: Long, displayCurrency: String): List<PortfolioRiskContributor> {
        val positions = portfolioAnalyzer.positions(userId, displayCurrency)
            .filter { position -> position.pricingStatus == PortfolioPositionPricingStatus.PRICED }
        val total = positions.sumOf { position -> position.marketValue.amount }
        if (total.signum() <= 0) {
            return emptyList()
        }
        return positions
            .sortedByDescending { position -> position.marketValue.amount }
            .take(MAX_CONTRIBUTORS)
            .map { position ->
                PortfolioRiskContributor(
                    instrumentId = position.instrumentId.canonical,
                    role = PortfolioRiskContributorRole.CONCENTRATION,
                    valuePercent = position.marketValue.amount.divide(total, CALC_SCALE, RoundingMode.HALF_UP)
                        .toDouble() * PERCENT_SCALE,
                )
            }
    }

    private fun drawdownContributors(days: List<RiskDay>, drawdown: Drawdown): List<PortfolioRiskContributor> {
        if (drawdown.endIndex <= drawdown.startIndex) {
            return emptyList()
        }
        val factors = mutableMapOf<String, Double>()
        for (day in days.subList(drawdown.startIndex + 1, drawdown.endIndex + 1)) {
            for ((instrumentId, value) in day.instrumentReturns) {
                factors[instrumentId] = (factors[instrumentId] ?: 1.0) * (1.0 + value)
            }
        }
        return factors.entries
            .asSequence()
            .map { entry -> entry.key to (entry.value - 1.0) * PERCENT_SCALE }
            .filter { (_, value) -> value < 0.0 }
            .sortedBy { (_, value) -> value }
            .take(MAX_CONTRIBUTORS)
            .map { (instrumentId, value) ->
                PortfolioRiskContributor(instrumentId, PortfolioRiskContributorRole.DRAWDOWN, value)
            }
            .toList()
    }

    private fun correlations(days: List<RiskDay>): List<PortfolioCorrelation> {
        val ids = days.flatMap { day -> day.instrumentReturns.keys }.distinct().sorted()
        val result = mutableListOf<PortfolioCorrelation>()
        for (firstIndex in ids.indices) {
            for (secondIndex in firstIndex + 1 until ids.size) {
                val firstId = ids[firstIndex]
                val secondId = ids[secondIndex]
                val pairs = days.mapNotNull { day ->
                    val first = day.instrumentReturns[firstId]
                    val second = day.instrumentReturns[secondId]
                    if (first == null || second == null) null else ReturnPair(first, second)
                }
                if (pairs.size < MINIMUM_EFFECTIVE_DAYS) {
                    continue
                }
                result.add(PortfolioCorrelation(firstId, secondId, correlation(pairs), pairs.size))
            }
        }
        return result
    }

    private fun correlation(pairs: List<ReturnPair>): Double {
        val firstAverage = pairs.map { pair -> pair.first }.average()
        val secondAverage = pairs.map { pair -> pair.second }.average()
        var covariance = 0.0
        var firstVariance = 0.0
        var secondVariance = 0.0
        for (pair in pairs) {
            val firstDistance = pair.first - firstAverage
            val secondDistance = pair.second - secondAverage
            covariance += firstDistance * secondDistance
            firstVariance += firstDistance * firstDistance
            secondVariance += secondDistance * secondDistance
        }
        val denominator = sqrt(firstVariance * secondVariance)
        return if (denominator == 0.0) 0.0 else covariance / denominator
    }

    private fun unavailable(
        userId: Long,
        displayCurrency: String,
        days: List<RiskDay>,
        skippedFxDays: Int,
        warning: String,
    ): PortfolioRiskSnapshot = PortfolioRiskSnapshot(
        displayCurrency = displayCurrency,
        asOf = days.lastOrNull()?.date,
        status = if (skippedFxDays > 0) PortfolioRiskStatus.FX_INCOMPLETE else PortfolioRiskStatus.INSUFFICIENT_HISTORY,
        warning = warning,
        effectiveDays = days.size,
        annualizedVolatilityPercent = null,
        maxDrawdownPercent = null,
        sharpeRatio = null,
        riskFreeRatePercent = RISK_FREE_RATE_PERCENT,
        riskFreeRateSource = RISK_FREE_RATE_SOURCE,
        contributors = concentrationContributors(userId, displayCurrency),
        correlations = emptyList(),
    )

    private fun warningOf(skippedFxDays: Int): String? {
        return if (skippedFxDays == 0) null else "$skippedFxDays days were excluded because historical FX rates were unavailable."
    }

    private data class DayAssembly(
        val days: List<RiskDay>,
        val skippedFxDays: Int,
    )

    private data class RiskDay(
        val date: LocalDate,
        val portfolioReturn: Double,
        val instrumentReturns: Map<String, Double>,
    )

    private data class ConvertedEntry(
        val instrumentId: String,
        val profitLoss: BigDecimal,
        val closeValue: BigDecimal,
        val returnRatio: Double,
    )

    private data class Drawdown(
        val lossPercent: Double,
        val startIndex: Int,
        val endIndex: Int,
    )

    private data class ReturnPair(
        val first: Double,
        val second: Double,
    )

    private companion object {
        private const val LOOKBACK_CALENDAR_DAYS = 400L
        private const val LOOKBACK_EFFECTIVE_DAYS = 252
        private const val MINIMUM_EFFECTIVE_DAYS = 60
        private const val ANNUALIZATION_DAYS = 252
        private const val MAX_CONTRIBUTORS = 3
        private const val CALC_SCALE = 10
        private const val PERCENT_SCALE = 100.0
        private const val RISK_FREE_RATE_PERCENT = 0.0
        private const val RISK_FREE_RATE_SOURCE = "ASSUMED_ZERO"
    }
}
