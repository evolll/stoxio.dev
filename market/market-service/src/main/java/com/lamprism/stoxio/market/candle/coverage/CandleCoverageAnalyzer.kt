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
        val missingIndexes = expectedDates.indices.filter { index -> expectedDates[index] !in storedDates }
        val gaps = buildGaps(expectedDates, missingIndexes)
        return CandleCoverage(
            status = if (gaps.isEmpty()) CandleCoverageStatus.COMPLETE else CandleCoverageStatus.INCOMPLETE,
            startDate = startDate,
            endDate = endDate,
            expectedObservationCount = expectedDates.size,
            storedObservationCount = expectedDates.count { date -> date in storedDates },
            gaps = gaps,
            exclusions = exclusions,
        )
    }

    private fun buildGaps(
        expectedDates: List<LocalDate>,
        missingIndexes: List<Int>,
    ): List<CandleGap> {
        if (missingIndexes.isEmpty()) {
            return emptyList()
        }
        val gaps = mutableListOf<CandleGap>()
        var segmentStart = missingIndexes.first()
        var segmentEnd = segmentStart
        for (index in missingIndexes.drop(1)) {
            if (index == segmentEnd + 1) {
                segmentEnd = index
                continue
            }
            gaps.add(toGap(expectedDates, segmentStart, segmentEnd))
            segmentStart = index
            segmentEnd = index
        }
        gaps.add(toGap(expectedDates, segmentStart, segmentEnd))
        return gaps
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
