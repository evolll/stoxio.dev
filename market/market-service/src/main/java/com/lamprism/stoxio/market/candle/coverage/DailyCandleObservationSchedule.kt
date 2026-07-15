package com.lamprism.stoxio.market.candle.coverage

import com.lamprism.stoxio.market.candle.CandleCoverageExclusion
import java.time.LocalDate

/**
 * Expected and explicitly excluded daily observations for one requested range.
 *
 * @author RollW
 */
data class DailyCandleObservationSchedule(
    val expectedDates: List<LocalDate>,
    val exclusions: List<CandleCoverageExclusion>,
)
