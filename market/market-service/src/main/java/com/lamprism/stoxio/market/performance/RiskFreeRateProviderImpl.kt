package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroQuery
import com.lamprism.stoxio.market.macro.MacroRegion
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.pow
import org.springframework.stereotype.Component

/**
 * Aligns persisted government yields to return dates with an explicit zero-rate fallback.
 *
 * @author RollW
 */
@Component
class RiskFreeRateProviderImpl(
    private val macroQuery: MacroQuery,
) : RiskFreeRateProvider {

    override fun dailyReturns(
        currency: String,
        tenor: RiskFreeRateTenor,
        observationDates: List<LocalDate>,
        annualizationFactor: Int,
    ): RiskFreeRateSeries {
        require(annualizationFactor > 0) {
            "Risk-free annualization factor must be positive."
        }
        val dates = observationDates.distinct().sorted()
        if (dates.isEmpty()) {
            return RiskFreeRateSeries(emptyList(), RiskFreeRateStatus.UNAVAILABLE)
        }
        if (currency.uppercase() != CNY) {
            return assumedZero(dates)
        }
        val rates = macroQuery.history(MacroRegion.CN, indicator(tenor), HISTORY_LIMIT)
        val observations = align(rates, dates, annualizationFactor) ?: return assumedZero(dates)
        return RiskFreeRateSeries(
            observations = observations,
            status = RiskFreeRateStatus.PROVIDED,
            source = SOURCE,
            dataDate = rates.lastOrNull()?.date,
        )
    }

    private fun align(
        rates: List<MacroDataPoint>,
        dates: List<LocalDate>,
        annualizationFactor: Int,
    ): List<PerformanceObservation>? {
        if (rates.isEmpty()) {
            return null
        }
        val sortedRates = rates.sortedBy(MacroDataPoint::date)
        val result = ArrayList<PerformanceObservation>(dates.size)
        var rateIndex = 0
        var effectiveRate: MacroDataPoint? = null
        for (date in dates) {
            while (rateIndex < sortedRates.size && !sortedRates[rateIndex].date.isAfter(date)) {
                effectiveRate = sortedRates[rateIndex]
                rateIndex += 1
            }
            val rate = effectiveRate ?: return null
            if (ChronoUnit.DAYS.between(rate.date, date) > MAXIMUM_STALENESS_DAYS) {
                return null
            }
            val annualRate = rate.value.movePointLeft(PERCENT_SCALE).toDouble()
            if (annualRate <= -1.0) {
                return null
            }
            val dailyReturn = (1.0 + annualRate).pow(1.0 / annualizationFactor) - 1.0
            result.add(PerformanceObservation(date, dailyReturn))
        }
        return result
    }

    private fun assumedZero(dates: List<LocalDate>): RiskFreeRateSeries {
        return RiskFreeRateSeries(
            observations = dates.map { date -> PerformanceObservation(date, 0.0) },
            status = RiskFreeRateStatus.ASSUMED_ZERO,
            source = ASSUMED_ZERO_SOURCE,
        )
    }

    private fun indicator(tenor: RiskFreeRateTenor): MacroIndicator = when (tenor) {
        RiskFreeRateTenor.THREE_MONTHS -> MacroIndicatorCatalog.TREASURY_3M
        RiskFreeRateTenor.ONE_YEAR -> MacroIndicatorCatalog.TREASURY_1Y
        RiskFreeRateTenor.THREE_YEARS -> MacroIndicatorCatalog.TREASURY_3Y
    }

    companion object {
        private const val CNY = "CNY"
        private const val SOURCE = "chinabond-government-yield-curve"
        private const val ASSUMED_ZERO_SOURCE = "assumed-zero"
        private const val HISTORY_LIMIT = 1_100
        private const val PERCENT_SCALE = 2
        private const val MAXIMUM_STALENESS_DAYS = 10L
    }
}
