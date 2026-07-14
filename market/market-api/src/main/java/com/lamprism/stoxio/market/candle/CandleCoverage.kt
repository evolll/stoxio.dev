package com.lamprism.stoxio.market.candle

import java.time.LocalDate

/**
 * Exact storage coverage for one requested candle window.
 *
 * @author RollW
 */
data class CandleCoverage(
    val status: CandleCoverageStatus,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val expectedObservationCount: Int,
    val storedObservationCount: Int,
    val gaps: List<CandleGap> = emptyList(),
    val exclusions: List<CandleCoverageExclusion> = emptyList(),
)
