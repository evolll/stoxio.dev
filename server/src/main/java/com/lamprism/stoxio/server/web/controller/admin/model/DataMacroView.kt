package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.market.macro.persistence.MacroDataEntity
import java.time.LocalDate

data class DataMacroView(
    val indicator: String,
    val region: String,
    val value: String?,
    val dataDate: LocalDate,
) {
    companion object {
        @JvmStatic
        fun from(entity: MacroDataEntity): DataMacroView = DataMacroView(
            indicator = entity.indicator.name,
            region = entity.region.name,
            value = entity.value.toPlainString(),
            dataDate = entity.dataDate,
        )
    }
}
