package com.lamprism.stoxio.market.quote

import com.lamprism.stoxio.market.InstrumentId

/**
 * Writes quote snapshots produced by market collection.
 *
 * @author RollW
 */
interface CollectedQuoteWriter {

    fun save(id: InstrumentId, quote: Quote)

    fun saveAll(quotes: Collection<CollectedQuote>)
}
