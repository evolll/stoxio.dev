package com.lamprism.stoxio.portfolio.analysis.pnl

/**
 * Published after a user's affected daily P/L series were rebuilt successfully.
 *
 * @author RollW
 */
data class DailyPnlRefreshCompletedEvent(
    val userId: Long,
)
