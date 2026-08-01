package com.lamprism.stoxio.market.performance

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.calendar.TradingCalendar
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.Semaphore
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
    private val cache: Cache<PerformanceCacheKey, InstrumentPerformanceResult> = Caffeine.newBuilder()
        .maximumSize(MAX_CACHE_SIZE)
        .expireAfterWrite(CACHE_TTL)
        .build()
    private val calculationPermits = Semaphore(MAX_CONCURRENT_CALCULATIONS, true)

    override fun latest(
        instrumentId: InstrumentId,
        window: InstrumentPerformanceWindow,
    ): InstrumentPerformanceResult {
        val marketDate = LocalDate.now(clock.withZone(MarketRegion.of(instrumentId.region).zoneId))
        val dataDate = tradingCalendar.lastTradingDay(instrumentId.region, marketDate)
        val cacheKey = PerformanceCacheKey(instrumentId.canonical, window, dataDate)
        return cache.get(cacheKey) { calculate(instrumentId, window, dataDate) }
    }

    private fun calculate(
        instrumentId: InstrumentId,
        window: InstrumentPerformanceWindow,
        dataDate: LocalDate,
    ): InstrumentPerformanceResult {
        acquireCalculationPermit()
        return try {
            calculateWithPermit(instrumentId, window, dataDate)
        } finally {
            calculationPermits.release()
        }
    }

    private fun calculateWithPermit(
        instrumentId: InstrumentId,
        window: InstrumentPerformanceWindow,
        dataDate: LocalDate,
    ): InstrumentPerformanceResult {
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

    private fun acquireCalculationPermit() {
        try {
            calculationPermits.acquire()
        } catch (cause: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("Interrupted while waiting to calculate instrument performance.", cause)
        }
    }

    private fun riskFreeRateTenor(window: InstrumentPerformanceWindow): RiskFreeRateTenor = when (window) {
        InstrumentPerformanceWindow.THREE_MONTHS -> RiskFreeRateTenor.THREE_MONTHS
        InstrumentPerformanceWindow.ONE_YEAR -> RiskFreeRateTenor.ONE_YEAR
        InstrumentPerformanceWindow.THREE_YEARS -> RiskFreeRateTenor.THREE_YEARS
    }

    companion object {
        private const val ANNUALIZATION_FACTOR = 252
        private const val MAX_CACHE_SIZE = 10_000L
        private const val MAX_CONCURRENT_CALCULATIONS = 2
        private val CACHE_TTL: Duration = Duration.ofMinutes(15)
    }

    private data class PerformanceCacheKey(
        val instrumentId: String,
        val window: InstrumentPerformanceWindow,
        val dataDate: LocalDate,
    )
}
