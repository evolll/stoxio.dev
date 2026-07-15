package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.calendar.TradingCalendar
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import java.time.Clock
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Provisions persisted return data and evaluates one exact fixed-size observation window.
 *
 * @author RollW
 */
@Component
class InstrumentPerformanceQueryImpl(
    private val totalReturnSeriesProvisioner: TotalReturnSeriesProvisioner,
    private val performanceAnalytics: PerformanceAnalytics,
    private val riskFreeRateProvider: RiskFreeRateProvider,
    private val tradingCalendar: TradingCalendar,
    private val clock: Clock,
) : InstrumentPerformanceQuery {

    override fun latest(
        instrumentId: InstrumentId,
        window: InstrumentPerformanceWindow,
    ): InstrumentPerformanceResult {
        val marketDate = LocalDate.now(clock.withZone(MarketRegion.of(instrumentId.region).zoneId))
        val dataDate = tradingCalendar.lastTradingDay(instrumentId.region, marketDate)
        val startDate = dataDate.minusMonths(window.historyMonths)
        val series = totalReturnSeriesProvisioner.provision(
            listOf(instrumentId),
            startDate,
            dataDate,
        ).single()
        val observations = series.observations.takeLast(window.targetObservationCount)
        val riskFreeRate = riskFreeRateProvider.dailyReturns(
            currency = InstrumentCurrency.of(instrumentId.type, instrumentId.region),
            tenor = riskFreeRateTenor(window),
            observationDates = observations.map(PerformanceObservation::date),
            annualizationFactor = ANNUALIZATION_FACTOR,
        )
        val performance = performanceAnalytics.analyze(
            PerformanceAnalysisInput(
                returns = observations,
                riskFreeReturns = riskFreeRate.observations,
                riskFreeRateStatus = riskFreeRate.status,
            ),
        )
        return InstrumentPerformanceResult(
            instrumentId = instrumentId,
            window = window,
            dataDate = dataDate,
            adjustmentBasis = series.adjustmentBasis,
            seriesStatus = series.status,
            performance = performance,
        )
    }

    private fun riskFreeRateTenor(window: InstrumentPerformanceWindow): RiskFreeRateTenor = when (window) {
        InstrumentPerformanceWindow.THREE_MONTHS -> RiskFreeRateTenor.THREE_MONTHS
        InstrumentPerformanceWindow.ONE_YEAR -> RiskFreeRateTenor.ONE_YEAR
        InstrumentPerformanceWindow.THREE_YEARS -> RiskFreeRateTenor.THREE_YEARS
    }

    companion object {
        private const val ANNUALIZATION_FACTOR = 252
    }
}
