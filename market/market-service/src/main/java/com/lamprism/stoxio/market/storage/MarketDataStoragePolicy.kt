package com.lamprism.stoxio.market.storage

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.instrument.CashInstrument

/**
 * Decides whether a market-data instrument should use durable market storage.
 *
 * @author RollW
 */
object MarketDataStoragePolicy {

    fun shouldPersist(id: InstrumentId): Boolean {
        return !CashInstrument.supports(id)
    }
}
