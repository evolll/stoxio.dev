package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId

/**
 * Manages a user's virtual holdings. All external operations use the canonical instrument id;
 * holding row ids are an implementation detail never exposed to callers.
 *
 * @author RollW
 */
interface HoldingProvider {
    /**
     * Removes the current holding snapshot for [instrumentId] owned by [userId].
     */
    fun remove(userId: Long, instrumentId: InstrumentId)

    /**
     * Returns every active holding (quantity > 0) owned by [userId].
     */
    fun listHoldings(userId: Long): List<Holding>
}
