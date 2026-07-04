package com.lamprism.stoxio.market.calendar

import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Calendar rule for continuous markets.
 *
 * @author RollW
 */
@Component
class ContinuousMarketRegionTradingCalendar : MarketRegionTradingCalendar {
    override fun supports(region: MarketRegion): Boolean =
        region == MarketRegion.CONTINUOUS

    override fun isTradingDay(region: MarketRegion, date: LocalDate): Boolean = true

    override fun lastTradingDay(region: MarketRegion, onOrBefore: LocalDate): LocalDate = onOrBefore
}
