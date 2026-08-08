package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.calendar.TradingCalendar
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import org.springframework.stereotype.Component

/**
 * Adjusts a requested local execution time into the next available market session.
 *
 * @author RollW
 */
@Component
class InvestmentPlanExecutionTimeResolver(
    private val tradingCalendar: TradingCalendar,
) {

    fun isTradingDay(instrumentId: InstrumentId, date: LocalDate): Boolean {
        return MarketRegion.of(instrumentId.region) == MarketRegion.CONTINUOUS ||
                tradingCalendar.isTradingDay(instrumentId.region, date)
    }

    fun resolve(instrumentId: InstrumentId, date: LocalDate, time: LocalTime): Instant {
        val marketRegion = MarketRegion.of(instrumentId.region)
        if (marketRegion == MarketRegion.CONTINUOUS) {
            return ZonedDateTime.of(date, time, marketRegion.zoneId).toInstant()
        }

        var candidateDate = date
        var candidateTime = time
        var attempts = 0
        while (attempts < MAX_LOOKAHEAD_DAYS) {
            if (!isTradingDay(instrumentId, candidateDate)) {
                candidateDate = candidateDate.plusDays(1)
                candidateTime = openingTime(marketRegion)
                attempts++
                continue
            }
            val adjustedTime = nextTradingTime(marketRegion, candidateTime)
            if (adjustedTime != null) {
                return ZonedDateTime.of(candidateDate, adjustedTime, marketRegion.zoneId).toInstant()
            }
            candidateDate = candidateDate.plusDays(1)
            candidateTime = openingTime(marketRegion)
            attempts++
        }
        return ZonedDateTime.of(candidateDate, candidateTime, marketRegion.zoneId).toInstant()
    }

    private fun nextTradingTime(region: MarketRegion, requestedTime: LocalTime): LocalTime? {
        for (session in sessionsOf(region)) {
            if (!requestedTime.isAfter(session.close)) {
                if (!requestedTime.isAfter(session.open)) {
                    return session.open
                }
                if (requestedTime.isBefore(session.close)) {
                    return requestedTime
                }
            }
        }
        return null
    }

    private fun openingTime(region: MarketRegion): LocalTime {
        return sessionsOf(region).first().open
    }

    private fun sessionsOf(region: MarketRegion): List<SessionWindow> {
        return when (region) {
            MarketRegion.CN -> listOf(
                SessionWindow(LocalTime.of(9, 30), LocalTime.of(11, 30)),
                SessionWindow(LocalTime.of(13, 0), LocalTime.of(15, 0)),
            )

            MarketRegion.US -> listOf(
                SessionWindow(LocalTime.of(9, 30), LocalTime.of(16, 0)),
            )

            MarketRegion.HK -> listOf(
                SessionWindow(LocalTime.of(9, 30), LocalTime.of(12, 0)),
                SessionWindow(LocalTime.of(13, 0), LocalTime.of(16, 0)),
            )

            MarketRegion.CONTINUOUS -> emptyList()
        }
    }

    private data class SessionWindow(
        val open: LocalTime,
        val close: LocalTime,
    )

    companion object {
        private const val MAX_LOOKAHEAD_DAYS = 370
    }
}
