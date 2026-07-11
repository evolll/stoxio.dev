package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.server.web.controller.market.CalendarBucket
import java.time.LocalDate

/**
 * One requested trading-calendar bucket with its close and compounded period return.
 *
 * @author RollW
 */
data class CalendarBucketView(
    val date: LocalDate,
    val period: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val close: Double,
    val changePercent: Double,
    val tradingDays: Int,
    val currency: String,
) {
    companion object {

        @JvmStatic
        fun from(bucket: CalendarBucket): CalendarBucketView = CalendarBucketView(
            date = bucket.date,
            period = bucket.period.name,
            startDate = bucket.startDate,
            endDate = bucket.endDate,
            close = bucket.close.amount.toDouble(),
            changePercent = bucket.changePercent,
            tradingDays = bucket.tradingDays,
            currency = bucket.close.currency,
        )
    }
}
