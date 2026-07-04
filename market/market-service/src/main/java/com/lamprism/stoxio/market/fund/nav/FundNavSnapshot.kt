package com.lamprism.stoxio.market.fund.nav

import java.time.LocalDate

/**
 * Latest fund NAV figures before they are shaped into a read-side valuation.
 *
 * @author RollW
 */
data class FundNavSnapshot(
    val name: String,
    val nav: Double,
    val estimatedNav: Double?,
    val estimatedChangePercent: Double?,
    val navDate: LocalDate?,
)
