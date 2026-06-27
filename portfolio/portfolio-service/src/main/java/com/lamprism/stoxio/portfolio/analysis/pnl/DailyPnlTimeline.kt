package com.lamprism.stoxio.portfolio.analysis.pnl

import java.time.LocalDate

/**
 * Read-only access to native daily P/L facts.
 *
 * @author RollW
 */
interface DailyPnlTimeline {
    fun entries(userId: Long, start: LocalDate, end: LocalDate): List<DailyPnlEntry>
}
