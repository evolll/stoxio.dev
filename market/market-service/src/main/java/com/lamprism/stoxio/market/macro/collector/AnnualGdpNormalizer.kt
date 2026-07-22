package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.market.macro.MacroDataPoint
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Normalizes source-specific GDP observations to annual nominal GDP in local currency.
 *
 * @author RollW
 */
object AnnualGdpNormalizer {

    fun fromCumulativeQuarterly(points: List<MacroDataPoint>): List<MacroDataPoint> =
        points
            .filter { point -> point.date.monthValue == DECEMBER }
            .map { point ->
                point.copy(
                    date = LocalDate.of(point.date.year, DECEMBER, 31),
                    period = point.date.year.toString(),
                )
            }

    fun fromQuarterlyAnnualized(points: List<MacroDataPoint>): List<MacroDataPoint> =
        points
            .groupBy { point -> point.date.year }
            .mapNotNull { (year, observations) -> annualObservation(year, observations) }

    private fun annualObservation(year: Int, observations: List<MacroDataPoint>): MacroDataPoint? {
        val quarterly = observations
            .filter { point -> point.date.monthValue in QUARTER_START_MONTHS }
            .distinctBy { point -> point.date.monthValue }
        if (quarterly.size != QUARTERS_PER_YEAR) {
            return null
        }
        val value = quarterly.fold(BigDecimal.ZERO) { total, point -> total.add(point.value) }
            .divide(BigDecimal.valueOf(QUARTERS_PER_YEAR.toLong()), VALUE_SCALE, RoundingMode.HALF_UP)
        return quarterly.first().copy(
            date = LocalDate.of(year, DECEMBER, 31),
            value = value,
            period = year.toString(),
        )
    }

    private const val DECEMBER = 12
    private const val QUARTERS_PER_YEAR = 4
    private const val VALUE_SCALE = 6
    private val QUARTER_START_MONTHS = setOf(1, 4, 7, 10)
}
