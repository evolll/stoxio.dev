package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.market.CashInstrument
import com.lamprism.stoxio.market.InstrumentId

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
