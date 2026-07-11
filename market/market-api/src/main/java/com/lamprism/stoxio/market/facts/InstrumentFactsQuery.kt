package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.market.InstrumentId

/**
 * Reads available valuation, financial report, and fund subscription facts for any instrument.
 *
 * @author RollW
 */
interface InstrumentFactsQuery {
    fun facts(instrumentId: InstrumentId, reportCount: Int = 1): InstrumentFactsSnapshot
}
