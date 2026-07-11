package com.lamprism.stoxio.server.web.controller.market

import com.lamprism.stoxio.market.candle.DailyChange
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/**
 * Aggregates a daily return series into displayable calendar buckets.
 *
 * @author RollW
 */
object CalendarAggregator {

    fun aggregate(daily: List<DailyChange>, period: CalendarBucketPeriod): List<CalendarBucket> {
        if (daily.isEmpty()) {
            return emptyList()
        }
        return daily.groupBy { change -> bucketKey(change.date, period) }
            .values
            .map { changes -> bucketOf(changes, period) }
            .sortedBy(CalendarBucket::date)
    }

    private fun bucketOf(changes: List<DailyChange>, period: CalendarBucketPeriod): CalendarBucket {
        val first = changes.first()
        val last = changes.last()
        return CalendarBucket(
            date = displayDate(first.date, period),
            period = period,
            startDate = first.date,
            endDate = last.date,
            close = last.close,
            changePercent = compoundReturn(changes),
            tradingDays = changes.size,
        )
    }

    private fun compoundReturn(changes: List<DailyChange>): Double {
        var factor = 1.0
        for (change in changes) {
            factor *= 1.0 + change.changePercent / PERCENT_SCALE
        }
        return (factor - 1.0) * PERCENT_SCALE
    }

    private fun bucketKey(date: LocalDate, period: CalendarBucketPeriod): Any = when (period) {
        CalendarBucketPeriod.DAY -> date
        CalendarBucketPeriod.WEEK -> "${date.get(IsoFields.WEEK_BASED_YEAR)}-W${date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
        CalendarBucketPeriod.MONTH -> "${date.year}-${date.monthValue}"
        CalendarBucketPeriod.YEAR -> date.year
    }

    private fun displayDate(date: LocalDate, period: CalendarBucketPeriod): LocalDate = when (period) {
        CalendarBucketPeriod.DAY -> date
        CalendarBucketPeriod.WEEK -> date.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        CalendarBucketPeriod.MONTH -> date.withDayOfMonth(1)
        CalendarBucketPeriod.YEAR -> LocalDate.of(date.year, 1, 1)
    }

    private const val PERCENT_SCALE = 100.0
}
