package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * @author RollW
 */
data class InstrumentView(
    val id: String,
    val code: String,
    val name: String,
    val type: InstrumentType,
    val region: Region,
    val currency: String,
) {
    companion object {

        @JvmStatic
        fun from(instrument: Instrument): InstrumentView = InstrumentView(
            id = instrument.id,
            code = instrument.code,
            name = instrument.name,
            type = instrument.type,
            region = instrument.region,
            currency = instrument.currency,
        )
    }
}
