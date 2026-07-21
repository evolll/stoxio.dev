package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.coverage.DailyCandlePublicationCalendar
import java.time.Clock
import java.time.DayOfWeek
import org.springframework.stereotype.Component

/**
 * Determines when a stored market snapshot can be reused without an intraday upstream request.
 *
 * Overseas holiday calendars are inferred from historical index bars, so a missing current session
 * is not enough to classify a weekday as a holiday. The policy therefore trusts only weekends and
 * the deterministic China calendar for closed-day decisions, while the publication cutoff covers a
 * known completed session for every exchange-backed instrument.
 *
 * @author RollW
 */
@Component
class MarketClosePolicy(
    private val tradingCalendar: TradingCalendar,
    private val dailyCandlePublicationCalendar: DailyCandlePublicationCalendar,
    private val clock: Clock,
) {

    fun isClosed(id: InstrumentId): Boolean {
        val marketRegion = MarketRegion.of(id.region)
        if (marketRegion == MarketRegion.CONTINUOUS) {
            return false
        }
        val localDate = clock.instant().atZone(marketRegion.zoneId).toLocalDate()
        if (localDate.dayOfWeek == DayOfWeek.SATURDAY || localDate.dayOfWeek == DayOfWeek.SUNDAY) {
            return true
        }
        if (id.region == Region.CN && tradingCalendar.lastTradingDay(id.region, localDate).isBefore(localDate)) {
            return true
        }
        return dailyCandlePublicationCalendar.latestExpectedDate(id, clock) == localDate
    }
}
