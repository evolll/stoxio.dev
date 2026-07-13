package com.lamprism.stoxio.portfolio.holding.projection

import com.lamprism.stoxio.market.InstrumentId

/**
 * Requests a holding lot projection refresh after source facts commit.
 *
 * @author RollW
 */
class HoldingLotRefreshRequestedEvent(
    val userId: Long,
    val instrumentId: InstrumentId,
)
