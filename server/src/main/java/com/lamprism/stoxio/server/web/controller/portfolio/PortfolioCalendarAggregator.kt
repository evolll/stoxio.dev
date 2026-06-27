package com.lamprism.stoxio.server.web.controller.portfolio

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.analysis.PortfolioCalendarEntry
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/**
 * Aggregates daily portfolio P/L entries into week/month/year buckets.
 *
 * @author RollW
 */
object PortfolioCalendarAggregator {

    fun aggregate(entries: List<PortfolioCalendarEntry>, period: String): List<PortfolioCalendarEntry> {
        if (period == "day" || entries.isEmpty()) {
            return entries
        }
        val currency = entries.first().profitLoss.currency
        return entries.groupBy { bucketKey(it.date, period) }.map { (_, bucket) ->
            val totalPl = bucket.sumOf { it.profitLoss.amount }
            val compoundPercent = bucket.fold(1.0) { acc, e -> acc * (1.0 + e.percent / 100.0) }
            val percent = (compoundPercent - 1.0) * 100.0
            val date = bucketDate(bucket.last().date, period)
            PortfolioCalendarEntry(date, Money.of(totalPl, currency), percent)
        }.sortedBy { it.date }
    }

    private fun bucketKey(date: LocalDate, period: String): Any = when (period) {
        "week" -> "${date.get(IsoFields.WEEK_BASED_YEAR)}-W${date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
        "month" -> "${date.year}-${date.monthValue}"
        "year" -> date.year
        else -> date
    }

    private fun bucketDate(date: LocalDate, period: String): LocalDate = when (period) {
        "week" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        "month" -> date.withDayOfMonth(1)
        "year" -> LocalDate.of(date.year, 1, 1)
        else -> date
    }
}
