package com.lamprism.stoxio.portfolio.holding.projection

import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant

/**
 * Rebuilds current holding lots from settled trades and portfolio events.
 *
 * @author RollW
 */
interface HoldingLotRefresher {

    fun refresh(userId: Long, instrumentId: InstrumentId): Instant

    fun invalidate(userId: Long, instrumentId: InstrumentId)
}
