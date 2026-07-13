package com.lamprism.stoxio.portfolio.holding.projection

import com.lamprism.stoxio.market.InstrumentId

/**
 * Signals that a source mutation raced with a holding projection refresh.
 *
 * @author RollW
 */
class HoldingLotProjectionStaleException(
    userId: Long,
    instrumentId: InstrumentId? = null,
) : IllegalStateException(message(userId, instrumentId)) {
    companion object {
        private fun message(userId: Long, instrumentId: InstrumentId?): String {
            if (instrumentId == null) {
                return "Holding projection is stale for user $userId."
            }
            return "Holding projection is stale for user $userId and ${instrumentId.canonical}."
        }
    }
}
