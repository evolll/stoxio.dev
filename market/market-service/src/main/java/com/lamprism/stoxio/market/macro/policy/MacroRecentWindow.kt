package com.lamprism.stoxio.market.macro.policy

import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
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
        if (indicator == MacroIndicatorCatalog.GDP) {
            return QUARTERLY_LIMIT
        }
        if (indicator in HIGH_FREQUENCY_INDICATORS) {
            return HIGH_FREQUENCY_LIMIT
        }
        return MONTHLY_LIMIT
    }

    fun filter(points: List<MacroDataPoint>, indicator: MacroIndicator): List<MacroDataPoint> {
        val earliest = earliestDate(indicator)
        return points
            .filter { !it.date.isBefore(earliest) }
            .sortedByDescending { it.date }
            .take(limitFor(indicator))
    }

    private fun yearsFor(indicator: MacroIndicator): Long {
        return if (indicator in HIGH_FREQUENCY_INDICATORS) {
            HIGH_FREQUENCY_YEARS
        } else {
            DEFAULT_YEARS
        }
    }

    private val HIGH_FREQUENCY_INDICATORS = setOf(
        MacroIndicatorCatalog.INTEREST_RATE,
        MacroIndicatorCatalog.TREASURY_3M,
        MacroIndicatorCatalog.TREASURY_1Y,
        MacroIndicatorCatalog.TREASURY_3Y,
        MacroIndicatorCatalog.TREASURY_10Y,
        MacroIndicatorCatalog.INITIAL_UNEMPLOYMENT_CLAIMS,
    )

    private const val DEFAULT_YEARS = 5L
    private const val HIGH_FREQUENCY_YEARS = 4L
    private const val MONTHLY_LIMIT = 60
    private const val QUARTERLY_LIMIT = 20
    private const val HIGH_FREQUENCY_LIMIT = 1_100
}
