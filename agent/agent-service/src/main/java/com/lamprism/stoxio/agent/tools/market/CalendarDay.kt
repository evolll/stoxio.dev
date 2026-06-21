package com.lamprism.stoxio.agent.tools.market

/**
 * Slim gain/loss calendar entry returned to the LLM: one trading day's percent change, dropping the
 * absolute close to keep the calendar payload small over a long window.
 *
 * @author RollW
 */
data class CalendarDay(
    val date: String,
    val changePercent: Double,
)
