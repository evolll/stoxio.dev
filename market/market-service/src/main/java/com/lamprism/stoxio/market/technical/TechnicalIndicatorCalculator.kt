package com.lamprism.stoxio.market.technical

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.sqrt
import org.springframework.stereotype.Component

/**
 * Calculates fixed-policy technical indicators from ordered daily candles.
 *
 * @author RollW
 */
@Component
class TechnicalIndicatorCalculator {

    fun calculate(
        instrumentId: String,
        candles: List<Candle>,
        adjustmentBasis: CandleAdjustmentBasis,
        includeRangeIndicators: Boolean = true,
    ): TechnicalAnalysisSnapshot {
        validate(candles)
        val closes = candles.map { candle -> candle.close.amount }
        val currency = candles.last().close.currency
        return TechnicalAnalysisSnapshot(
            instrumentId = instrumentId,
            asOf = candles.last().date,
            adjustmentBasis = adjustmentBasis,
            status = TechnicalAnalysisStatus.AVAILABLE,
            availableCandles = candles.size,
            warning = null,
            movingAverages = TechnicalIndicatorPolicy.movingAveragePeriods.associateWith { period ->
                money(simpleMovingAverage(closes, period), currency)
            },
            exponentialMovingAverages = TechnicalIndicatorPolicy.exponentialMovingAveragePeriods.associateWith { period ->
                money(
                    exponentialMovingAverageSeries(closes, period).last()
                        ?: throw IllegalStateException("EMA requires sufficient candles."),
                    currency,
                )
            },
            macd = macd(closes, currency),
            rsi = TechnicalIndicatorPolicy.rsiPeriods.associateWith { period -> rsi(closes, period) },
            kdj = if (includeRangeIndicators) kdj(candles) else null,
            bollingerBands = bollingerBands(closes, currency),
        )
    }

    private fun macd(closes: List<BigDecimal>, currency: String): Macd {
        val shortSeries = exponentialMovingAverageSeries(closes, TechnicalIndicatorPolicy.macdShortPeriod)
        val longSeries = exponentialMovingAverageSeries(closes, TechnicalIndicatorPolicy.macdLongPeriod)
        val line = mutableListOf<BigDecimal>()
        for (index in closes.indices) {
            val short = shortSeries[index]
            val long = longSeries[index]
            if (short != null && long != null) {
                line.add(short.subtract(long))
            }
        }
        val signal = exponentialMovingAverageSeries(line, TechnicalIndicatorPolicy.macdSignalPeriod).last()
            ?: throw IllegalStateException("MACD signal requires sufficient candles.")
        val currentLine = line.last()
        return Macd(
            line = money(currentLine, currency),
            signal = money(signal, currency),
            histogram = money(
                currentLine.subtract(signal).multiply(BigDecimal(TechnicalIndicatorPolicy.macdHistogramMultiplier)),
                currency,
            ),
        )
    }

    private fun kdj(candles: List<Candle>): Kdj {
        var k = BigDecimal("50")
        var d = BigDecimal("50")
        val smoothingPeriod = BigDecimal(TechnicalIndicatorPolicy.kdjSmoothingPeriod)
        val retainedPeriods = BigDecimal(TechnicalIndicatorPolicy.kdjSmoothingPeriod - 1)
        for (index in TechnicalIndicatorPolicy.kdjPeriod - 1..candles.lastIndex) {
            val window = candles.subList(index - TechnicalIndicatorPolicy.kdjPeriod + 1, index + 1)
            val highest = window.maxOf { candle -> candle.high.amount }
            val lowest = window.minOf { candle -> candle.low.amount }
            val range = highest.subtract(lowest)
            val rsv = if (range.signum() == 0) {
                BigDecimal("50")
            } else {
                candles[index].close.amount.subtract(lowest)
                    .multiply(BigDecimal("100"))
                    .divide(range, MathContext.DECIMAL64)
            }
            k = k.multiply(retainedPeriods).add(rsv).divide(smoothingPeriod, MathContext.DECIMAL64)
            d = d.multiply(retainedPeriods).add(k).divide(smoothingPeriod, MathContext.DECIMAL64)
        }
        return Kdj(
            k = k.toDouble(),
            d = d.toDouble(),
            j = k.multiply(BigDecimal(3)).subtract(d.multiply(BigDecimal(2))).toDouble(),
        )
    }

    private fun bollingerBands(closes: List<BigDecimal>, currency: String): BollingerBands {
        val values = closes.takeLast(TechnicalIndicatorPolicy.bollingerPeriod)
        val middle = average(values)
        val variance = values.sumOf { value ->
            val distance = value.subtract(middle).toDouble()
            distance * distance
        } / values.size
        val deviation = BigDecimal.valueOf(sqrt(variance))
            .multiply(BigDecimal(TechnicalIndicatorPolicy.bollingerDeviationMultiplier))
        return BollingerBands(
            upper = money(middle.add(deviation), currency),
            middle = money(middle, currency),
            lower = money(middle.subtract(deviation), currency),
        )
    }

    private fun rsi(closes: List<BigDecimal>, period: Int): Double {
        var gains = BigDecimal.ZERO
        var losses = BigDecimal.ZERO
        for (index in 1..period) {
            val change = closes[index].subtract(closes[index - 1])
            if (change.signum() > 0) {
                gains = gains.add(change)
            } else {
                losses = losses.add(change.abs())
            }
        }
        var averageGain = gains.divide(BigDecimal(period), MathContext.DECIMAL64)
        var averageLoss = losses.divide(BigDecimal(period), MathContext.DECIMAL64)
        for (index in period + 1..closes.lastIndex) {
            val change = closes[index].subtract(closes[index - 1])
            val gain = if (change.signum() > 0) change else BigDecimal.ZERO
            val loss = if (change.signum() < 0) change.abs() else BigDecimal.ZERO
            averageGain =
                averageGain.multiply(BigDecimal(period - 1)).add(gain).divide(BigDecimal(period), MathContext.DECIMAL64)
            averageLoss =
                averageLoss.multiply(BigDecimal(period - 1)).add(loss).divide(BigDecimal(period), MathContext.DECIMAL64)
        }
        if (averageGain.signum() == 0 && averageLoss.signum() == 0) {
            return 50.0
        }
        if (averageLoss.signum() == 0) {
            return 100.0
        }
        if (averageGain.signum() == 0) {
            return 0.0
        }
        val relativeStrength = averageGain.divide(averageLoss, MathContext.DECIMAL64)
        return BigDecimal("100").subtract(
            BigDecimal("100").divide(BigDecimal.ONE.add(relativeStrength), MathContext.DECIMAL64),
        ).toDouble()
    }

    private fun simpleMovingAverage(values: List<BigDecimal>, period: Int): BigDecimal =
        average(values.takeLast(period))

    private fun exponentialMovingAverageSeries(values: List<BigDecimal>, period: Int): List<BigDecimal?> {
        val result = MutableList<BigDecimal?>(values.size) { null }
        var previous: BigDecimal? = null
        val multiplier = BigDecimal(2).divide(BigDecimal(period + 1), MathContext.DECIMAL64)
        for (index in period - 1..values.lastIndex) {
            previous = if (previous == null) {
                average(values.subList(index - period + 1, index + 1))
            } else {
                values[index].subtract(previous).multiply(multiplier).add(previous)
            }
            result[index] = previous
        }
        return result
    }

    private fun average(values: List<BigDecimal>): BigDecimal = values.fold(BigDecimal.ZERO, BigDecimal::add)
        .divide(BigDecimal(values.size), MathContext.DECIMAL64)

    private fun money(amount: BigDecimal, currency: String): Money = Money.of(amount, currency)

    private fun validate(candles: List<Candle>) {
        require(candles.size >= TechnicalIndicatorPolicy.minimumCandles) {
            "Technical indicators require at least ${TechnicalIndicatorPolicy.minimumCandles} candles."
        }
        val currency = candles.first().close.currency
        var previousDate = candles.first().date.minusDays(1)
        for (candle in candles) {
            require(candle.date.isAfter(previousDate)) {
                "Technical indicator candles must be unique and strictly ordered."
            }
            require(
                candle.open.currency == currency &&
                        candle.high.currency == currency &&
                        candle.low.currency == currency &&
                        candle.close.currency == currency,
            ) {
                "Technical indicator candles must use one currency."
            }
            require(
                candle.open.amount.signum() > 0 &&
                        candle.high.amount.signum() > 0 &&
                        candle.low.amount.signum() > 0 &&
                        candle.close.amount.signum() > 0 &&
                        candle.high.amount >= candle.low.amount,
            ) {
                "Technical indicator candles contain invalid prices."
            }
            previousDate = candle.date
        }
    }
}
