package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId

/**
 * Read model for settled trade facts used by portfolio projections.
 *
 * @author RollW
 */
interface SettledTradeQuery {
    fun byUser(userId: Long): List<Trade>

    fun byUserAndInstrument(userId: Long, instrumentId: InstrumentId): List<Trade>

    fun byInstrument(instrumentId: InstrumentId): List<Trade>

    fun instrumentIds(): Set<InstrumentId>
}
