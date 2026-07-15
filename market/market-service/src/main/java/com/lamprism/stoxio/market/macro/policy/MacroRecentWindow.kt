package com.lamprism.stoxio.market.macro.policy

import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import java.time.LocalDate

/**
 * Keeps macroeconomic collection and reads focused on recent data.
 *
 * @author RollW
 */
object MacroRecentWindow {

    fun earliestDate(indicator: MacroIndicator, today: LocalDate = LocalDate.now()): LocalDate {
        return today.minusYears(yearsFor(indicator))
    }

    fun limitFor(indicator: MacroIndicator): Int {
        return when (indicator) {
            MacroIndicator.GDP -> QUARTERLY_LIMIT
            MacroIndicator.INTEREST_RATE,
            MacroIndicator.TREASURY_3M,
            MacroIndicator.TREASURY_1Y,
            MacroIndicator.TREASURY_3Y,
            MacroIndicator.TREASURY_10Y -> HIGH_FREQUENCY_LIMIT
            else -> MONTHLY_LIMIT
        }
    }

    fun filter(points: List<MacroDataPoint>, indicator: MacroIndicator): List<MacroDataPoint> {
        val earliest = earliestDate(indicator)
        return points
            .filter { !it.date.isBefore(earliest) }
            .sortedByDescending { it.date }
            .take(limitFor(indicator))
    }

    private fun yearsFor(indicator: MacroIndicator): Long {
        return when (indicator) {
            MacroIndicator.INTEREST_RATE,
            MacroIndicator.TREASURY_3M,
            MacroIndicator.TREASURY_1Y,
            MacroIndicator.TREASURY_3Y,
            MacroIndicator.TREASURY_10Y -> HIGH_FREQUENCY_YEARS
            else -> DEFAULT_YEARS
        }
    }

    private const val DEFAULT_YEARS = 5L
    private const val HIGH_FREQUENCY_YEARS = 4L
    private const val MONTHLY_LIMIT = 60
    private const val QUARTERLY_LIMIT = 20
    private const val HIGH_FREQUENCY_LIMIT = 1_100
}
