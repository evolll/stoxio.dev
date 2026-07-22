package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.Region
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.springframework.stereotype.Component

/**
 * Determines when a stored market snapshot can be reused without an intraday upstream request.
 *
 * Overseas holiday calendars are inferred from historical index bars, so a missing current session
 * is not enough to classify a weekday as a holiday. The policy therefore trusts only weekends and
 * the deterministic China calendar for closed-day decisions. Stored data is reused only when it
 * covers the latest session completed before the current local market time.
 *
 * @author RollW
 */
@Component
class MarketClosePolicy(
    private val tradingCalendar: TradingCalendar,
    private val clock: Clock,
) {

    fun canReuseSnapshot(id: InstrumentId, snapshotDate: LocalDate): Boolean {
        val completedSession = latestCompletedSession(id.region) ?: return false
        return !snapshotDate.isBefore(completedSession)
    }

    fun latestCompletedSession(region: Region): LocalDate? {
        val marketRegion = MarketRegion.of(region)
        if (marketRegion == MarketRegion.CONTINUOUS) {
            return null
        }
        val localDateTime = clock.instant().atZone(marketRegion.zoneId)
        val localDate = localDateTime.toLocalDate()
        if (localDate.dayOfWeek == DayOfWeek.SATURDAY || localDate.dayOfWeek == DayOfWeek.SUNDAY) {
            return tradingCalendar.lastTradingDay(region, localDate)
        }
        if (region == Region.CN && tradingCalendar.lastTradingDay(region, localDate).isBefore(localDate)) {
            return tradingCalendar.lastTradingDay(region, localDate)
        }
        val session = SESSION_WINDOWS[region] ?: return null
        if (!localDateTime.toLocalTime().isBefore(session.open) &&
            localDateTime.toLocalTime().isBefore(session.close)
        ) {
            return null
        }
        val referenceDate = if (localDateTime.toLocalTime().isBefore(session.open)) {
            localDate.minusDays(1)
        } else {
            localDate
        }
        return tradingCalendar.lastTradingDay(region, referenceDate)
    }

    private data class SessionWindow(
        val open: LocalTime,
        val close: LocalTime,
    )

    private companion object {
        private val SESSION_WINDOWS = mapOf(
            Region.CN to SessionWindow(LocalTime.of(9, 15), LocalTime.of(15, 10)),
            Region.HK to SessionWindow(LocalTime.of(9, 0), LocalTime.of(16, 10)),
            Region.US to SessionWindow(LocalTime.of(9, 30), LocalTime.of(16, 10)),
        )
    }
}
