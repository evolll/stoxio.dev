package com.lamprism.stoxio.market.fund

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal
import java.time.LocalDate

/**
 * One constituent instrument in a fund's disclosed portfolio for a reporting date.
 *
 * Funds disclose holdings on a fixed cadence, so this is a point-in-time snapshot rather than a live
 * view. [reportDate] is the disclosure's reporting date (for example 2024-12-31) and [level] is how
 * complete that disclosure is (see [DisclosureLevel]): a quarterly report lists only the top
 * holdings, an interim/annual report lists the full portfolio. [weightPercent] is the position's
 * share of the fund's net value; it is what drives a constituent-weighted self-estimated NAV.
 *
 * [name], [lastPrice] and [changePercent] are filled in on read from the constituent's live quote
 * rather than persisted (the disclosure stores only the relation and weight). They are null when the
 * constituent has no resolvable quote.
 *
 * @param instrumentId the constituent's canonical id (for example "STOCK.CN.600519",
 *        "ETF.CN.159659", or for a QDII fund's Hong Kong holdings, "STOCK.HK.00700")
 * @param name the constituent's name, filled from the live quote, when available
 * @param weightPercent the percent of the fund's net value held in this instrument
 * @param shares the number of shares held, in tens of thousands as disclosed, when available
 * @param marketValue the position market value as disclosed, when available
 * @param reportDate the disclosure's reporting date (for example 2024-12-31)
 * @param level how complete the disclosure for [reportDate] is
 * @param lastPrice the constituent's latest price, filled from the live quote, when available
 * @param changePercent the constituent's day change percent, filled from the live quote, when available
 *
 * @author RollW
 */
data class FundHolding(
    val instrumentId: String,
    val name: String?,
    val weightPercent: Double,
    val shares: BigDecimal?,
    val marketValue: BigDecimal?,
    val reportDate: LocalDate,
    val level: DisclosureLevel,
    val lastPrice: Money? = null,
    val changePercent: Double? = null,
)
