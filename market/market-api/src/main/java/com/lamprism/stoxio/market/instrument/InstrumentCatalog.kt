package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * Read boundary for active persisted instrument catalog entries.
 *
 * @author RollW
 */
interface InstrumentCatalog {
    fun activeInstruments(
        type: InstrumentType,
        region: Region,
        page: Int,
        pageSize: Int,
    ): List<Instrument>
}
