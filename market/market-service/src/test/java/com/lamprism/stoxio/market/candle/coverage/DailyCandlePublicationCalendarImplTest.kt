package com.lamprism.stoxio.market.candle.coverage

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.TradingCalendar
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guards market-local publication cutoff handling for complete daily bars.
 *
 * @author RollW
 */
class DailyCandlePublicationCalendarImplTest {

    private val calendar = DailyCandlePublicationCalendarImpl(PassthroughTradingCalendar())

    @Test
    fun `waits until the exchange publication cutoff`() {
        val id = InstrumentId.of(InstrumentType.STOCK, Region.CN, "600519")

        assertEquals(
            LocalDate.of(2026, 7, 13),
            calendar.latestExpectedDate(id, clockAt("2026-07-14T09:00:00Z")),
        )
        assertEquals(
            LocalDate.of(2026, 7, 14),
            calendar.latestExpectedDate(id, clockAt("2026-07-14T11:00:00Z")),
        )
    }

    @Test
    fun `uses the later fund valuation cutoff`() {
        val id = InstrumentId.of(InstrumentType.FUND, Region.CN, "000001")

        assertEquals(
            LocalDate.of(2026, 7, 13),
            calendar.latestExpectedDate(id, clockAt("2026-07-14T14:00:00Z")),
        )
        assertEquals(
            LocalDate.of(2026, 7, 14),
            calendar.latestExpectedDate(id, clockAt("2026-07-14T15:30:00Z")),
        )
    }

    private fun clockAt(instant: String): Clock = Clock.fixed(Instant.parse(instant), ZoneOffset.UTC)

    private class PassthroughTradingCalendar : TradingCalendar {
        override fun isTradingDay(region: Region, date: LocalDate): Boolean = true

        override fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate = onOrBefore
    }
}
