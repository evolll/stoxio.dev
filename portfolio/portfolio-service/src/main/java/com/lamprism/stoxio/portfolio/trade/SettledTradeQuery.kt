package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId

/**
 * Read model for settled trade facts used by portfolio projections.
 *
 * @author RollW
 */
interface SettledTradeQuery {
    fun byUserAndInstrumentAfter(
        userId: Long,
        instrumentId: InstrumentId,
        after: Trade?,
        limit: Int,
    ): List<Trade>

    fun firstByUserAndInstrument(userId: Long, instrumentId: InstrumentId): Trade?

    fun firstByInstrument(instrumentId: InstrumentId): Trade?

    fun instrumentIdsByUserAfter(userId: Long, afterInstrumentId: String?, limit: Int): List<InstrumentId>

    fun userIdsByInstrumentAfter(instrumentId: InstrumentId, afterUserId: Long?, limit: Int): List<Long>

    fun userIdsAfter(afterUserId: Long?, limit: Int): List<Long>

    fun instrumentIdsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId>
}
