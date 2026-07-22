package com.lamprism.stoxio.market.macro

import java.math.BigDecimal
import java.time.LocalDate

/**
 * A single macroeconomic data observation.
 *
 * @param indicator the macro indicator this point belongs to
 * @param region the economic region this observation is for
 * @param date the reporting date
 * @param value the complete numeric indicator value without a unit
 * @param period source reporting period when available, e.g. "2026" for annual GDP
 *
 * @author RollW
 */
data class MacroDataPoint(
    val indicator: MacroIndicator,
    val region: MacroRegion,
    val date: LocalDate,
    val value: BigDecimal,
    val period: String? = null,
)
