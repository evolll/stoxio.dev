package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * Instrument type and region fully enumerated by one catalog source.
 *
 * @author RollW
 */
data class InstrumentCatalogScope(
    val type: InstrumentType,
    val region: Region,
)
