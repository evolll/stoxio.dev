package com.lamprism.stoxio.market.event

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.technical.TechnicalAnalysisQuery
import com.lamprism.stoxio.market.technical.TechnicalAnalysisStatus
import java.time.LocalDate
import kotlin.math.sqrt
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * Derives completed-day instrument metrics only after the corresponding candles are persisted.
 *
 * @author RollW
 */
@Component
class DailyInstrumentMetricPublisher(
    private val marketQuery: MarketQuery,
    private val technicalAnalysisQuery: TechnicalAnalysisQuery,
    private val eventPublisher: ApplicationEventPublisher,
) {

    fun publish(instrumentId: InstrumentId, asOfDate: LocalDate) {
        val candles = marketQuery.candles(
            instrumentId,
            CandlePeriod.DAILY,
            asOfDate.minusDays(LOOKBACK_CALENDAR_DAYS),
            asOfDate,
            CandleAdjustmentBasis.FORWARD_ADJUSTED,
        ).filter { candle -> !candle.date.isAfter(asOfDate) }
            .sortedBy(Candle::date)
        if (candles.lastOrNull()?.date != asOfDate) {
            return
        }
        dailyChangePercent(candles)?.let { value ->
            publish(instrumentId.canonical, "DAILY_CHANGE_PERCENT", value, asOfDate)
        }
        realizedVolatilityPercent(candles)?.let { value ->
            publish(instrumentId.canonical, "REALIZED_VOLATILITY_PERCENT", value, asOfDate)
        }
        val technicalAnalysis = technicalAnalysisQuery.onDate(instrumentId, asOfDate)
        if (technicalAnalysis.status != TechnicalAnalysisStatus.AVAILABLE) {
            return
        }
        technicalAnalysis.rsi.forEach { (period, value) ->
            publish(instrumentId.canonical, "RSI_$period", value, asOfDate)
        }
    }

    private fun dailyChangePercent(candles: List<Candle>): Double? {
        if (candles.size < 2) {
            return null
        }
        val previousClose = candles[candles.lastIndex - 1].close.amount
        if (previousClose.signum() == 0) {
            return null
        }
        return candles.last().close.amount.subtract(previousClose)
            .divide(previousClose, CALCULATION_SCALE, ROUNDING_MODE)
            .toDouble() * PERCENT_SCALE
    }

    private fun realizedVolatilityPercent(candles: List<Candle>): Double? {
        val returns = candles.takeLast(VOLATILITY_RETURN_COUNT + 1)
            .zipWithNext { previous, current ->
                val previousClose = previous.close.amount
                if (previousClose.signum() == 0) {
                    null
                } else {
                    current.close.amount.subtract(previousClose)
                        .divide(previousClose, CALCULATION_SCALE, ROUNDING_MODE)
                        .toDouble()
                }
            }.filterNotNull()
        if (returns.size < VOLATILITY_RETURN_COUNT) {
            return null
        }
        val average = returns.average()
        val variance = returns.sumOf { value -> (value - average) * (value - average) } / (returns.size - 1)
        return sqrt(variance) * sqrt(ANNUALIZATION_DAYS.toDouble()) * PERCENT_SCALE
    }

    private fun publish(instrumentId: String, metric: String, value: Double, asOfDate: LocalDate) {
        eventPublisher.publishEvent(InstrumentMetricEvent(instrumentId, metric, value, asOfDate))
    }

    private companion object {
        private const val LOOKBACK_CALENDAR_DAYS = 400L
        private const val VOLATILITY_RETURN_COUNT = 60
        private const val ANNUALIZATION_DAYS = 252
        private const val PERCENT_SCALE = 100.0
        private const val CALCULATION_SCALE = 12
        private val ROUNDING_MODE = java.math.RoundingMode.HALF_UP
    }
}
