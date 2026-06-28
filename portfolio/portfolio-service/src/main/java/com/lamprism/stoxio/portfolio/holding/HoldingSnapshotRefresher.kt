package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId

/**
 * Rebuilds current holding snapshots from settled trades and portfolio events.
 *
 * @author RollW
 */
interface HoldingSnapshotRefresher {

    fun refresh(userId: Long, instrumentId: InstrumentId)
}
