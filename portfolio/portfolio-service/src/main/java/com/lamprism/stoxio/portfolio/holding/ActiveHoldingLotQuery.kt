package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId

/**
 * Read model for active holding lots.
 *
 * @author RollW
 */
interface ActiveHoldingLotQuery {
    fun byUser(userId: Long): List<HoldingLot>

    fun instrumentIds(): Set<InstrumentId>
}
