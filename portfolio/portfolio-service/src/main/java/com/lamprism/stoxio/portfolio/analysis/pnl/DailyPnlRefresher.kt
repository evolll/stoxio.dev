package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.market.InstrumentId
import java.util.concurrent.CompletableFuture

/**
 * Refreshes stored daily P/L facts after portfolio trades change the held quantity timeline.
 *
 * @author RollW
 */
interface DailyPnlRefresher {

    fun refresh(userId: Long): CompletableFuture<Boolean>

    /**
     * Refreshes only the changed instrument while coalescing concurrent requests for the same user.
     */
    fun refresh(userId: Long, instrumentId: InstrumentId): CompletableFuture<Boolean>

    fun rebuild(userId: Long): Boolean

    /**
     * Fills missing trailing market days before a read that depends on the daily series.
     */
    fun ensureCurrent(userId: Long): Boolean
}
