package com.lamprism.stoxio.portfolio.trade

/**
 * Attempts to advance trade records that are waiting for market data.
 *
 * @author RollW
 */
interface PendingTradeSettler {
    fun settlePending(limit: Int): Int
}
