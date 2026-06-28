package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId

/**
 * Read-only portfolio holding book for analysis and reporting use cases.
 *
 * @author RollW
 */
interface HoldingBook {
    fun activeSnapshots(userId: Long): List<HoldingSnapshot>

    fun activeSnapshots(userId: Long, instrumentId: InstrumentId): List<HoldingSnapshot>
}
