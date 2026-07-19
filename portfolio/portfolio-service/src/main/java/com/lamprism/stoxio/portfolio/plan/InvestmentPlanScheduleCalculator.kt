package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.springframework.stereotype.Component

/**
 * Computes materialized and projected occurrences without persisting future work.
 *
 * @author RollW
 */
@Component
class InvestmentPlanScheduleCalculator(
    private val executionTimeResolver: InvestmentPlanExecutionTimeResolver,
) {

    fun dueOccurrences(
        rule: InvestmentPlanRuleSnapshot,
        activeFromAt: Instant,
        lastScheduledAt: Instant?,
        now: Instant,
        limit: Int,
    ): List<Instant> {
        return occurrences(rule, activeFromAt, lastScheduledAt, now, limit)
    }

    fun nextOccurrence(
        rule: InvestmentPlanRuleSnapshot,
        activeFromAt: Instant,
        lastScheduledAt: Instant?,
    ): Instant? {
        return occurrences(rule, activeFromAt, lastScheduledAt, null, 1).firstOrNull()
    }

    private fun occurrences(
        rule: InvestmentPlanRuleSnapshot,
        activeFromAt: Instant,
        lastScheduledAt: Instant?,
        upperBound: Instant?,
        limit: Int,
    ): List<Instant> {
        if (limit <= 0) {
            return emptyList()
        }
        val instrumentId = InstrumentId.parse(rule.instrumentId)
        val zone = zoneOf(instrumentId)
        var lowerBound = maxInstant(activeFromAt, lastScheduledAt)
        var date = dateAt(lowerBound, zone)
        if (date.isBefore(rule.startDate)) {
            date = rule.startDate
        }

        val result = ArrayList<Instant>(limit)
        var attempts = 0
        while (attempts < MAX_SEARCH_DAYS && result.size < limit) {
            if (rule.endDate != null && date.isAfter(rule.endDate)) {
                break
            }
            if (matches(rule, date)) {
                val scheduledAt = executionTimeResolver.resolve(instrumentId, date, rule.executionTime)
                if (scheduledAt.isAfter(lowerBound)) {
                    if (rule.endDate != null &&
                        scheduledAt.atZone(zone).toLocalDate().isAfter(rule.endDate)
                    ) {
                        break
                    }
                    if (upperBound != null && scheduledAt.isAfter(upperBound)) {
                        break
                    }
                    result.add(scheduledAt)
                    lowerBound = scheduledAt
                }
            }
            date = date.plusDays(1)
            attempts++
        }
        return result
    }

    private fun matches(rule: InvestmentPlanRuleSnapshot, date: LocalDate): Boolean {
        return when (rule.frequency) {
            InvestmentPlanFrequency.DAILY -> isTradingDayForDaily(rule, date)
            InvestmentPlanFrequency.WEEKLY -> date.dayOfWeek.value == rule.weekday
            InvestmentPlanFrequency.MONTHLY -> date.dayOfMonth == minOf(rule.dayOfMonth ?: 1, date.lengthOfMonth())
        }
    }

    private fun isTradingDayForDaily(rule: InvestmentPlanRuleSnapshot, date: LocalDate): Boolean {
        return executionTimeResolver.isTradingDay(InstrumentId.parse(rule.instrumentId), date)
    }

    private fun dateAt(instant: Instant, zone: ZoneId): LocalDate {
        return instant.atZone(zone).toLocalDate()
    }

    private fun zoneOf(instrumentId: InstrumentId): ZoneId {
        return MarketRegion.of(instrumentId.region).zoneId
    }

    private fun maxInstant(first: Instant, second: Instant?): Instant {
        if (second == null || !second.isAfter(first)) {
            return first
        }
        return second
    }

    companion object {
        private const val MAX_SEARCH_DAYS = 10_000
    }
}
