package com.lamprism.stoxio.market.candle

import com.lamprism.stoxio.market.InstrumentId

/**
 * Writes candle bars produced by market collection.
 *
 * @author RollW
 */
interface CollectedCandleWriter {

    fun save(id: InstrumentId, candle: Candle)
}
