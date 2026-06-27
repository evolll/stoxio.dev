package com.lamprism.stoxio.portfolio.analysis.pnl

/**
 * Refreshes stored daily P/L facts after portfolio trades change the held quantity timeline.
 *
 * @author RollW
 */
interface DailyPnlRefresher {
    fun refresh(userId: Long)
}
