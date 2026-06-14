package com.lamprism.stoxio.market

import java.math.BigDecimal

/**
 * One constituent stock in a fund's disclosed portfolio for a reporting quarter.
 *
 * Funds disclose holdings quarterly, so this is a point-in-time snapshot rather than a live view.
 * [weightPercent] is the position's share of the fund's net value; it is what drives a
 * constituent-weighted self-estimated NAV.
 *
 * @param code the constituent stock's bare market code (for example "600519")
 * @param name the constituent stock's name
 * @param weightPercent the percent of the fund's net value held in this stock
 * @param shares the number of shares held, in tens of thousands as disclosed, when available
 * @param marketValue the position market value as disclosed, when available
 * @param quarter the reporting period label (for example "2024年1季度股票投资明细")
 *
 * @author RollW
 */
data class FundHolding(
    val code: String,
    val name: String,
    val weightPercent: Double,
    val shares: BigDecimal?,
    val marketValue: BigDecimal?,
    val quarter: String,
)
