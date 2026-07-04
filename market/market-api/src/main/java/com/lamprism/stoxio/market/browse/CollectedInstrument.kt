package com.lamprism.stoxio.market.browse

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * Stored instrument row exposed through the admin browsing boundary.
 *
 * @author RollW
 */
data class CollectedInstrument(
    val code: String,
    val name: String,
    val type: InstrumentType,
    val region: Region,
    val watched: Boolean,
)
