package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId

/**
 * Read-only lot book for analysis and reporting use cases.
 *
 * @author RollW
 */
interface HoldingLotBook {
    fun activeLots(userId: Long): List<HoldingLot>

    fun activeLots(userId: Long, instrumentId: InstrumentId): List<HoldingLot>
}
