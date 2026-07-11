package com.lamprism.stoxio.server.web.controller.market

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * One calendar display interval derived from adjusted daily returns.
 *
 * @author RollW
 */
data class CalendarBucket(
    val date: LocalDate,
    val period: CalendarBucketPeriod,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val close: Money,
    val changePercent: Double,
    val tradingDays: Int,
)
