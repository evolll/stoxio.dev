package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId

/**
 * Read model for active holding snapshots.
 *
 * @author RollW
 */
interface ActiveHoldingQuery {
    fun byUser(userId: Long): List<Holding>

    fun instrumentIds(): Set<InstrumentId>
}
