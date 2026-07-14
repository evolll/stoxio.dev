package com.lamprism.stoxio.portfolio.analysis.performance

/**
 * Fixed historical windows for portfolio performance analysis.
 *
 * @author RollW
 */
enum class PortfolioPerformanceWindow(
    val lookbackCalendarDays: Long,
    val targetObservationCount: Int,
    val minimumObservationCount: Int,
) {
    ONE_YEAR(500, 252, 60),
    THREE_YEARS(1_200, 756, 240),
    ALL(36_500, Int.MAX_VALUE, 60),
}
