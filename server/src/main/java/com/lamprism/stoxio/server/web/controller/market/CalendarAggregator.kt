package com.lamprism.stoxio.server.web.controller.market

import com.lamprism.stoxio.market.candle.DailyChange
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/**
 * Aggregates a daily change series into week/month/year buckets. Each bucket's changePercent is
 * the compound return over the period (first open to last close), not a simple sum.
 *
 * @author RollW
 */
object CalendarAggregator {

    fun aggregate(daily: List<DailyChange>, period: String): List<DailyChange> {
        if (period == "day" || daily.isEmpty()) {
            return daily
        }
        val grouped = daily.groupBy { bucketKey(it.date, period) }
        return grouped.values.map { bucket ->
            val first = bucket.first()
            val last = bucket.last()
            val firstOpen = if (first.changePercent != 0.0) {
                last.close.amount.toDouble() / compoundFactor(bucket)
            } else {
                first.close.amount.toDouble()
            }
            val lastClose = last.close.amount.toDouble()
            val percent = if (firstOpen != 0.0) {
                (lastClose - firstOpen) / firstOpen * 100.0
            } else {
                0.0
            }
            DailyChange(bucketDate(last.date, period), last.close, percent)
        }.sortedBy { it.date }
    }

    private fun compoundFactor(bucket: List<DailyChange>): Double {
        var factor = 1.0
        for (day in bucket) {
            factor *= (1.0 + day.changePercent / 100.0)
        }
        return factor
    }

    private fun bucketKey(date: LocalDate, period: String): Any = when (period) {
        "week" -> "${date.get(IsoFields.WEEK_BASED_YEAR)}-W${date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
        "month" -> "${date.year}-${date.monthValue}"
        "year" -> date.year
        else -> date
    }

    private fun bucketDate(date: LocalDate, period: String): LocalDate = when (period) {
        "week" -> date.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        "month" -> date.withDayOfMonth(1)
        "year" -> LocalDate.of(date.year, 1, 1)
        else -> date
    }
}
