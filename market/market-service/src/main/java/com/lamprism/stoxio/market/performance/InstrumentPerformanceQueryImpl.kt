package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.calendar.TradingCalendar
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
        val performance = performanceAnalytics.analyze(
            PerformanceAnalysisInput(
                returns = series.observations.takeLast(window.targetObservationCount),
                riskFreeRateStatus = RiskFreeRateStatus.ASSUMED_ZERO,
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
}
