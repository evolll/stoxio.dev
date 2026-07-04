package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.TradingCalendar
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import org.springframework.stereotype.Service

/**
 * Default price attribution date resolver.
 *
 * @author RollW
 */
@Service
class PriceDateResolverImpl(
    private val tradeDateResolver: TradeDateResolver,
    private val tradingCalendar: TradingCalendar,
) : PriceDateResolver {
    override fun resolve(instrumentId: InstrumentId, tradedAt: OffsetDateTime): LocalDate {
        if (instrumentId.type != InstrumentType.FUND) {
            return tradeDateResolver.resolve(instrumentId, tradedAt)
        }
        val localTime = tradedAt.toInstant().atZone(zoneOf(instrumentId.region)).toLocalTime()
        val localDate = tradeDateResolver.resolve(instrumentId, tradedAt)
        if (localTime.isBefore(FUND_NAV_CUTOFF) && tradingCalendar.isTradingDay(instrumentId.region, localDate)) {
            return localDate
        }
        return nextTradingDay(instrumentId, localDate.plusDays(1))
    }

    private fun nextTradingDay(instrumentId: InstrumentId, fromDate: LocalDate): LocalDate {
        var date = fromDate
        repeat(MAX_LOOKAHEAD_DAYS) {
            if (tradingCalendar.isTradingDay(instrumentId.region, date)) {
                return date
            }
            date = date.plusDays(1)
        }
        return date
    }

    private fun zoneOf(region: Region): ZoneId {
        return when (region) {
            Region.CN -> ZoneId.of("Asia/Shanghai")
            Region.HK -> ZoneId.of("Asia/Hong_Kong")
            Region.US -> ZoneId.of("America/New_York")
            Region.GLOBAL -> ZoneId.of("UTC")
        }
    }

    companion object {
        private val FUND_NAV_CUTOFF: LocalTime = LocalTime.of(15, 0)
        private const val MAX_LOOKAHEAD_DAYS = 14
    }
}
