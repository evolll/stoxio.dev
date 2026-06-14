package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentType

/**
 * @author RollW
 */
data class InstrumentView(
    val id: String,
    val code: String,
    val name: String,
    val type: InstrumentType,
    val currency: String?,
) {
    companion object {

        @JvmStatic
        fun from(instrument: Instrument): InstrumentView = InstrumentView(
            id = instrument.id,
            code = instrument.code,
            name = instrument.name,
            type = instrument.type,
            currency = instrument.currency,
        )
    }
}
