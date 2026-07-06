package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId

/**
 * Rebuilds current holding lots from settled trades and portfolio events.
 *
 * @author RollW
 */
interface HoldingLotRefresher {

    fun refresh(userId: Long, instrumentId: InstrumentId)
}
