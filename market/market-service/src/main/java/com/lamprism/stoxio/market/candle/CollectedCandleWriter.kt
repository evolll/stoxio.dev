package com.lamprism.stoxio.market.candle

import com.lamprism.stoxio.market.InstrumentId

/**
 * Writes candle bars produced by market collection.
 *
 * @author RollW
 */
interface CollectedCandleWriter {

    fun save(id: InstrumentId, candle: Candle)

    /**
     * Persists a collection of candles in one repository batch when the implementation supports it.
     */
    fun saveAll(id: InstrumentId, candles: Collection<Candle>) {
        candles.forEach { candle -> save(id, candle) }
    }
}
