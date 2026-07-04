package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.currency.InstrumentCurrency

/**
 * Built-in cash positions represented by currency ids.
 *
 * Cash ids are useful in discovery, watchlists, and portfolio views. Their market data is
 * synthesized on demand and must not be persisted as ordinary instrument, quote, or candle rows.
 *
 * @author RollW
 */
object CashInstrument {

    fun supports(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CURRENCY && region != Region.GLOBAL
    }

    fun supports(id: InstrumentId): Boolean {
        return supports(id.type, id.region) &&
                id.code.equals(InstrumentCurrency.of(id.type, id.region), ignoreCase = true)
    }
}
