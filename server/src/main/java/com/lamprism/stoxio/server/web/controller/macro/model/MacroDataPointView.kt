package com.lamprism.stoxio.server.web.controller.macro.model

import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Web-layer projection for a macro-economic data point. Provides a stable API contract independent
 * of service-layer changes.
 *
 * @author RollW
 */
data class MacroDataPointView(
    val indicator: MacroIndicator,
    val region: MacroRegion,
    val date: LocalDate,
    val value: BigDecimal,
    val period: String?,
    val unit: String?,
) {
    companion object {
        @JvmStatic
        fun from(point: MacroDataPoint): MacroDataPointView = MacroDataPointView(
            indicator = point.indicator,
            region = point.region,
            date = point.date,
            value = point.value,
            period = point.period,
            unit = point.unit,
        )
    }
}
