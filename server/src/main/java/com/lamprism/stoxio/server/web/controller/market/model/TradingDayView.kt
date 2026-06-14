package com.lamprism.stoxio.server.web.controller.market.model

import java.time.LocalDate

/**
 * Whether a queried date is a trading session for an instrument's market, and the latest session on
 * or before it. The frontend uses this to label that a screen is showing the previous session's data
 * on a non-trading day.
 *
 * @author RollW
 */
data class TradingDayView(
    val date: LocalDate,
    val isTradingDay: Boolean,
    val lastTradingDay: LocalDate,
)
