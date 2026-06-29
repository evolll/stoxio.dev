package com.lamprism.stoxio.portfolio.holding

/**
 * Manages a user's virtual holdings. Holding row ids are an implementation detail never exposed to
 * callers.
 *
 * @author RollW
 */
interface HoldingProvider {
    /**
     * Returns every active holding (quantity > 0) owned by [userId].
     */
    fun listHoldings(userId: Long): List<Holding>
}
