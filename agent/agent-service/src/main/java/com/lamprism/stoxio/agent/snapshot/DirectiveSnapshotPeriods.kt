package com.lamprism.stoxio.agent.snapshot

/**
 * Maps directive period hints to bounded daily candle windows.
 *
 * @author RollW
 */
object DirectiveSnapshotPeriods {

    fun limit(period: String?, defaultLimit: Int): Int {
        return when (period?.trim()?.lowercase()) {
            "1w", "week" -> 7
            "1m", "month" -> 30
            "3m" -> 90
            "6m" -> 180
            "1y", "year" -> 250
            "all" -> 500
            else -> defaultLimit
        }
    }
}
