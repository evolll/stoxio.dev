package com.lamprism.stoxio.market.candle.coverage

import com.lamprism.stoxio.market.candle.CandleCoverageExclusion
import com.lamprism.stoxio.market.candle.CandleCoverageExclusionReason
import com.lamprism.stoxio.market.candle.CandleCoverageStatus
import com.lamprism.stoxio.market.candle.CandleGapKind
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guards exact head, internal, and tail candle gap classification.
 *
 * @author RollW
 */
class CandleCoverageAnalyzerTest {

    private val analyzer = CandleCoverageAnalyzer()

    @Test
    fun `classifies all missing segments`() {
        val expectedDates = (0L..4L).map(BASE_DATE::plusDays)
        val storedDates = setOf(expectedDates[1], expectedDates[3])

        val coverage = analyzer.analyze(
            startDate = expectedDates.first(),
            endDate = expectedDates.last(),
            expectedDates = expectedDates,
            storedDates = storedDates,
            exclusions = emptyList(),
        )

        assertEquals(CandleCoverageStatus.INCOMPLETE, coverage.status)
        assertEquals(
            listOf(CandleGapKind.HEAD, CandleGapKind.INTERNAL, CandleGapKind.TAIL),
            coverage.gaps.map { it.kind })
        assertEquals(5, coverage.expectedObservationCount)
        assertEquals(2, coverage.storedObservationCount)
    }

    @Test
    fun `does not count excluded dates as missing`() {
        val expectedDate = BASE_DATE
        val excludedDate = BASE_DATE.plusDays(1)

        val coverage = analyzer.analyze(
            startDate = expectedDate,
            endDate = excludedDate,
            expectedDates = listOf(expectedDate),
            storedDates = setOf(expectedDate),
            exclusions = listOf(
                CandleCoverageExclusion(excludedDate, CandleCoverageExclusionReason.NON_TRADING_DAY),
            ),
        )

        assertEquals(CandleCoverageStatus.COMPLETE, coverage.status)
        assertEquals(1, coverage.exclusions.size)
    }

    companion object {
        private val BASE_DATE: LocalDate = LocalDate.of(2026, 7, 13)
    }
}
