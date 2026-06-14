package com.lamprism.stoxio.market.macro

import java.math.BigDecimal
import java.time.LocalDate

/**
 * A single macro-economic data observation.
 *
 * @param indicator the macro indicator this point belongs to
 * @param region the economic region this observation is for
 * @param date the reporting date
 * @param value the primary indicator value
 * @param period human-readable period label, e.g. "2026年第一季度" for GDP quarterly
 * @param unit unit of measurement, e.g. "亿元", "%"
 *
 * @author RollW
 */
data class MacroDataPoint(
    val indicator: MacroIndicator,
    val region: MacroRegion,
    val date: LocalDate,
    val value: BigDecimal,
    val period: String? = null,
    val unit: String? = null,
)
