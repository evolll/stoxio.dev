package com.lamprism.stoxio.market.calendar

import java.time.LocalDate

/**
 * Trading-day rule for one or more market regions.
 *
 * @author RollW
 */
interface MarketRegionTradingCalendar {
    fun supports(region: MarketRegion): Boolean

    fun isTradingDay(region: MarketRegion, date: LocalDate): Boolean

    fun lastTradingDay(region: MarketRegion, onOrBefore: LocalDate): LocalDate
}
