package com.lamprism.stoxio.market.candle.coverage

import com.lamprism.stoxio.market.candle.CandleCoverage
import com.lamprism.stoxio.market.candle.CandleCoverageExclusion
import com.lamprism.stoxio.market.candle.CandleCoverageStatus
import com.lamprism.stoxio.market.candle.CandleGap
import com.lamprism.stoxio.market.candle.CandleGapKind
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Compares expected and stored observation dates without performing I/O.
 *
 * @author RollW
 */
@Component
class CandleCoverageAnalyzer {

    fun analyze(
        startDate: LocalDate,
        endDate: LocalDate,
        expectedDates: List<LocalDate>,
        storedDates: Set<LocalDate>,
        exclusions: List<CandleCoverageExclusion>,
    ): CandleCoverage {
        val gaps = ArrayList<CandleGap>()
        var storedObservationCount = 0
        var missingStartIndex = -1
        for (index in expectedDates.indices) {
            if (expectedDates[index] in storedDates) {
                storedObservationCount++
                if (missingStartIndex >= 0) {
                    gaps.add(toGap(expectedDates, missingStartIndex, index - 1))
                    missingStartIndex = -1
                }
            } else if (missingStartIndex < 0) {
                missingStartIndex = index
            }
        }
        if (missingStartIndex >= 0) {
            gaps.add(toGap(expectedDates, missingStartIndex, expectedDates.lastIndex))
        }
        return CandleCoverage(
            status = if (gaps.isEmpty()) CandleCoverageStatus.COMPLETE else CandleCoverageStatus.INCOMPLETE,
            startDate = startDate,
            endDate = endDate,
            expectedObservationCount = expectedDates.size,
            storedObservationCount = storedObservationCount,
            gaps = gaps,
            exclusions = exclusions,
        )
    }

    private fun toGap(
        expectedDates: List<LocalDate>,
        startIndex: Int,
        endIndex: Int,
    ): CandleGap = CandleGap(
        startDate = expectedDates[startIndex],
        endDate = expectedDates[endIndex],
        kind = gapKind(expectedDates, startIndex, endIndex),
    )

    private fun gapKind(
        expectedDates: List<LocalDate>,
        startIndex: Int,
        endIndex: Int,
    ): CandleGapKind {
        val startsAtHead = startIndex == 0
        val endsAtTail = endIndex == expectedDates.lastIndex
        return when {
            startsAtHead && endsAtTail -> CandleGapKind.FULL
            startsAtHead -> CandleGapKind.HEAD
            endsAtTail -> CandleGapKind.TAIL
            else -> CandleGapKind.INTERNAL
        }
    }
}
