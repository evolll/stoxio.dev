package com.lamprism.stoxio.market.macro.collector

import java.math.BigDecimal
import java.time.LocalDate

/**
 * One dated standard-tenor ChinaBond government yield curve.
 *
 * @author RollW
 */
data class ChinaBondTreasuryYieldCurve(
    val date: LocalDate,
    val threeMonthPercent: BigDecimal,
    val oneYearPercent: BigDecimal,
    val threeYearPercent: BigDecimal,
    val tenYearPercent: BigDecimal,
)
