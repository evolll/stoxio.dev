package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.market.persistence.InstrumentEntity

data class DataInstrumentView(
    val code: String,
    val name: String,
    val type: String,
    val region: String,
    val watched: Boolean,
) {
    companion object {
        @JvmStatic
        fun from(entity: InstrumentEntity): DataInstrumentView = DataInstrumentView(
            code = entity.code.toString(),
            name = entity.name,
            type = entity.type.name,
            region = entity.region.name,
            watched = entity.watched,
        )
    }
}
