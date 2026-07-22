package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.market.macro.MacroDataPoint
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth

/**
 * Converts a monthly level series to its year-over-year percentage change.
 *
 * @author RollW
 */
object YearOverYearNormalizer {

    fun fromMonthlyLevels(points: List<MacroDataPoint>): List<MacroDataPoint> {
        val pointsByMonth = points.associateBy { point -> YearMonth.from(point.date) }
        return points.mapNotNull { point ->
            val previous = pointsByMonth[YearMonth.from(point.date).minusYears(1)] ?: return@mapNotNull null
            if (previous.value.signum() == 0) {
                return@mapNotNull null
            }
            point.copy(
                value = percentageChange(point.value, previous.value),
                period = YearMonth.from(point.date).toString(),
            )
        }
    }

    private fun percentageChange(current: BigDecimal, previous: BigDecimal): BigDecimal =
        current.divide(previous, CALCULATION_SCALE, RoundingMode.HALF_UP)
            .subtract(BigDecimal.ONE)
            .multiply(ONE_HUNDRED)
            .setScale(RESULT_SCALE, RoundingMode.HALF_UP)

    private const val CALCULATION_SCALE = 12
    private const val RESULT_SCALE = 6
    private val ONE_HUNDRED = BigDecimal.valueOf(100)
}
