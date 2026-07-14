package com.lamprism.stoxio.market.performance

/**
 * Fixed observation windows for instrument performance analysis.
 *
 * @author RollW
 */
enum class InstrumentPerformanceWindow(
    val targetObservationCount: Int,
    val historyMonths: Long,
) {
    THREE_MONTHS(63, 6),
    ONE_YEAR(252, 18),
    THREE_YEARS(756, 48),
}
