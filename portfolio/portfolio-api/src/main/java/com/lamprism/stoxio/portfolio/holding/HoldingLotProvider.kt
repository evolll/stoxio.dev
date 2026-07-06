package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId

/**
 * Reads active holding lots. Lot row ids are implementation details never exposed to callers.
 *
 * @author RollW
 */
interface HoldingLotProvider {
    /**
     * Returns every active lot (quantity > 0) owned by [userId].
     */
    fun listLots(userId: Long): List<HoldingLot>

    /**
     * Returns active lots for one current-user position, oldest first.
     */
    fun listLots(userId: Long, instrumentId: InstrumentId): List<HoldingLot>
}
