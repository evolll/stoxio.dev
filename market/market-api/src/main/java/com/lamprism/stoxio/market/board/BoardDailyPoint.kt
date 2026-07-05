package com.lamprism.stoxio.market.board

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * One board's closing value on a single date. Stored once per board per day, so the series is a
 * stable end-of-day history rather than a live feed.
 *
 * @param date the trading day
 * @param closeValue the board's index level or aggregate value at close
 * @param changePercent the day's percent change
 *
 * @author RollW
 */
data class BoardDailyPoint(
    val date: LocalDate,
    val closeValue: Money,
    val changePercent: Double,
    val quality: String = "OFFICIAL",
    val coverage: Double? = null,
)
