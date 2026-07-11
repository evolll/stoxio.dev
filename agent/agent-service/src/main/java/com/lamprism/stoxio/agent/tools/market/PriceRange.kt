package com.lamprism.stoxio.agent.tools.market

import com.lamprism.stoxio.market.candle.Candle
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Compact adjusted-daily price summary for an explicit calendar interval.
 *
 * @author RollW
 */
data class PriceRange(
    val instrumentId: String,
    val adjustmentBasis: String,
    val startDate: String,
    val endDate: String,
    val tradingDays: Int,
    val firstClose: String,
    val latestClose: String,
    val highestClose: String,
    val highestCloseDate: String,
    val lowestClose: String,
    val lowestCloseDate: String,
    val totalChangePercent: Double,
) {

    companion object {

        fun from(instrumentId: String, candles: List<Candle>): PriceRange {
            val first = candles.first()
            val last = candles.last()
            val highest = candles.maxBy { candle -> candle.close.amount }
            val lowest = candles.minBy { candle -> candle.close.amount }
            val totalChangePercent = if (first.close.amount.signum() == 0) {
                0.0
            } else {
                last.close.amount
                    .subtract(first.close.amount)
                    .multiply(PERCENT)
                    .divide(first.close.amount, SCALE, RoundingMode.HALF_UP)
                    .toDouble()
            }
            return PriceRange(
                instrumentId = instrumentId,
                adjustmentBasis = "FORWARD_ADJUSTED",
                startDate = first.date.toString(),
                endDate = last.date.toString(),
                tradingDays = candles.size,
                firstClose = first.close.toCompactString(),
                latestClose = last.close.toCompactString(),
                highestClose = highest.close.toCompactString(),
                highestCloseDate = highest.date.toString(),
                lowestClose = lowest.close.toCompactString(),
                lowestCloseDate = lowest.date.toString(),
                totalChangePercent = totalChangePercent,
            )
        }

        private val PERCENT = BigDecimal.valueOf(100L)
        private const val SCALE = 4
    }
}
