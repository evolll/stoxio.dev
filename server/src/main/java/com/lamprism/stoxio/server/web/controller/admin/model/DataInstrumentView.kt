package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.market.browse.CollectedInstrument

data class DataInstrumentView(
    val code: String,
    val name: String,
    val type: String,
    val region: String,
    val watched: Boolean,
) {
    companion object {
        @JvmStatic
        fun from(instrument: CollectedInstrument): DataInstrumentView = DataInstrumentView(
            code = instrument.code,
            name = instrument.name,
            type = instrument.type.name,
            region = instrument.region.name,
            watched = instrument.watched,
        )
    }
}
