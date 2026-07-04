package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.Region
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Default trading calendar facade.
 *
 * @author RollW
 */
@Service
class TradingCalendarImpl(
    rules: List<MarketRegionTradingCalendar>,
) : TradingCalendar {

    private val rulesByRegion = MarketRegion.entries.associateWith { region ->
        rules.firstOrNull { rule -> rule.supports(region) }
            ?: throw IllegalStateException("No trading calendar rule registered for $region.")
    }

    override fun isTradingDay(region: Region, date: LocalDate): Boolean {
        val marketRegion = MarketRegion.of(region)
        return ruleFor(marketRegion).isTradingDay(marketRegion, date)
    }

    override fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate {
        val marketRegion = MarketRegion.of(region)
        return ruleFor(marketRegion).lastTradingDay(marketRegion, onOrBefore)
    }

    private fun ruleFor(region: MarketRegion): MarketRegionTradingCalendar =
        rulesByRegion[region]
            ?: throw IllegalStateException("No trading calendar rule registered for $region.")
}
