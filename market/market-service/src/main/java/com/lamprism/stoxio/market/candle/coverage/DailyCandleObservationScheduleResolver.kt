package com.lamprism.stoxio.market.candle.coverage

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.calendar.TradingCalendar
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandleCoverageExclusion
import com.lamprism.stoxio.market.candle.CandleCoverageExclusionReason
import com.lamprism.stoxio.market.instrument.catalog.InstrumentObservationBoundary
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Resolves expected observation days from trading calendars and verified lifecycle boundaries.
 *
 * @author RollW
 */
@Component
class DailyCandleObservationScheduleResolver(
    private val tradingCalendar: TradingCalendar,
    private val instrumentRepository: InstrumentRepository,
) {

    fun resolve(
        id: InstrumentId,
        adjustmentBasis: CandleAdjustmentBasis,
        startDate: LocalDate,
        endDate: LocalDate,
        latestExpectedDate: LocalDate,
        storedDates: Set<LocalDate>,
    ): DailyCandleObservationSchedule {
        val boundary = instrumentRepository.findByCode(id)
            ?.catalogMetadata
            ?.observationBoundaries
            ?.firstOrNull { value -> value.adjustmentBasis == adjustmentBasis }
        val expectedDates = mutableListOf<LocalDate>()
        val exclusions = mutableListOf<CandleCoverageExclusion>()
        var date = startDate
        while (!date.isAfter(endDate)) {
            val exclusion = exclusionReason(id, date, latestExpectedDate, storedDates, boundary)
            if (exclusion == null) {
                expectedDates.add(date)
            } else {
                exclusions.add(CandleCoverageExclusion(date, exclusion))
            }
            date = date.plusDays(1)
        }
        return DailyCandleObservationSchedule(expectedDates, exclusions)
    }

    private fun exclusionReason(
        id: InstrumentId,
        date: LocalDate,
        latestExpectedDate: LocalDate,
        storedDates: Set<LocalDate>,
        boundary: InstrumentObservationBoundary?,
    ): CandleCoverageExclusionReason? {
        if (date.isAfter(latestExpectedDate)) {
            return CandleCoverageExclusionReason.UPSTREAM_PENDING
        }
        if (!tradingCalendar.isTradingDay(id.region, date)) {
            return if (id.type == InstrumentType.FUND) {
                CandleCoverageExclusionReason.NON_VALUATION_DAY
            } else {
                CandleCoverageExclusionReason.NON_TRADING_DAY
            }
        }
        if (date in storedDates || boundary == null || !isVerified(date, boundary)) {
            return null
        }
        val firstObservationDate = boundary.firstObservationDate
        if (firstObservationDate != null && date.isBefore(firstObservationDate)) {
            return CandleCoverageExclusionReason.NOT_LISTED_YET
        }
        val terminationDate = boundary.terminationDate
        if (terminationDate != null && date.isAfter(terminationDate)) {
            return CandleCoverageExclusionReason.AFTER_TERMINATION
        }
        if (firstObservationDate != null && !date.isBefore(firstObservationDate)) {
            return if (id.type == InstrumentType.FUND) {
                CandleCoverageExclusionReason.NON_VALUATION_DAY
            } else {
                CandleCoverageExclusionReason.SUSPENDED
            }
        }
        return null
    }

    private fun isVerified(date: LocalDate, boundary: InstrumentObservationBoundary): Boolean {
        return !date.isBefore(boundary.verifiedFromDate) && !date.isAfter(boundary.verifiedThroughDate)
    }
}
