package com.lamprism.stoxio.market.candle

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * A single day's close and its change relative to the previous trading day.
 *
 * @author RollW
 */
data class DailyChange(
    val date: LocalDate,
    val close: Money,
    val changePercent: Double,
)
