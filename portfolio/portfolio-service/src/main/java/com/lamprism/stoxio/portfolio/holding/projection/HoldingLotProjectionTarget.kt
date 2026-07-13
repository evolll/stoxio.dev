package com.lamprism.stoxio.portfolio.holding.projection

import com.lamprism.stoxio.market.InstrumentId

/**
 * Identifies one materialized holding projection that requires recalculation.
 *
 * @author RollW
 */
data class HoldingLotProjectionTarget(
    val userId: Long,
    val instrumentId: InstrumentId,
)
