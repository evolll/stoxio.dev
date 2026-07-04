package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.market.browse.CollectedMacroData
import java.time.LocalDate

data class DataMacroView(
    val indicator: String,
    val region: String,
    val value: String?,
    val dataDate: LocalDate,
) {
    companion object {
        @JvmStatic
        fun from(data: CollectedMacroData): DataMacroView = DataMacroView(
            indicator = data.indicator.name,
            region = data.region.name,
            value = data.value.toPlainString(),
            dataDate = data.dataDate,
        )
    }
}
