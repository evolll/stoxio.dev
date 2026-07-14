package com.lamprism.stoxio.market.candle.coverage

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.calendar.TradingCalendar
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import org.springframework.stereotype.Component

/**
 * Region-aware publication cutoff policy for complete daily bars.
 *
 * @author RollW
 */
@Component
class DailyCandlePublicationCalendarImpl(
    private val tradingCalendar: TradingCalendar,
) : DailyCandlePublicationCalendar {

    override fun latestExpectedDate(id: InstrumentId, clock: Clock): LocalDate {
        val marketRegion = MarketRegion.of(id.region)
        val localNow = clock.instant().atZone(marketRegion.zoneId)
        val candidateDate = if (localNow.toLocalTime().isBefore(publicationCutoff(id))) {
            localNow.toLocalDate().minusDays(1)
        } else {
            localNow.toLocalDate()
        }
        return tradingCalendar.lastTradingDay(id.region, candidateDate)
    }

    private fun publicationCutoff(id: InstrumentId): LocalTime {
        if (id.type == InstrumentType.FUND) {
            return FUND_PUBLICATION_CUTOFF
        }
        return when (id.region) {
            Region.CN, Region.HK -> ASIA_EXCHANGE_PUBLICATION_CUTOFF
            Region.US -> US_EXCHANGE_PUBLICATION_CUTOFF
            Region.GLOBAL -> CONTINUOUS_MARKET_PUBLICATION_CUTOFF
        }
    }

    companion object {
        private val ASIA_EXCHANGE_PUBLICATION_CUTOFF: LocalTime = LocalTime.of(18, 0)
        private val US_EXCHANGE_PUBLICATION_CUTOFF: LocalTime = LocalTime.of(20, 0)
        private val FUND_PUBLICATION_CUTOFF: LocalTime = LocalTime.of(23, 0)
        private val CONTINUOUS_MARKET_PUBLICATION_CUTOFF: LocalTime = LocalTime.MAX
    }
}
