package com.lamprism.stoxio.market

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * A fund's valuation from two independent angles, so a user can compare them.
 *
 * The official figures come straight from EastMoney: [officialNav] is the last published unit net
 * value and [officialEstimate] is EastMoney's own intraday estimate. The self-computed figures are
 * derived here from the live prices of the fund's disclosed constituents: [selfEstimate] applies the
 * constituent-weighted intraday move to [officialNav]. The two estimates rarely match exactly
 * because disclosed holdings lag and exclude bonds and cash, which is precisely why both are shown.
 *
 * @param navDate the date [officialNav] was published
 * @param officialNav the last published unit net value
 * @param officialEstimate EastMoney's intraday NAV estimate, when published
 * @param officialEstimatePercent EastMoney's estimated change percent versus the last NAV
 * @param selfEstimate the constituent-weighted NAV estimate, when constituents are available
 * @param selfEstimatePercent the constituent-weighted estimated change percent
 * @param constituentCoverage the share of net value covered by the disclosed constituents used in
 *        the self estimate, as a percent, so the UI can convey how complete the estimate is
 *
 * @author RollW
 */
data class FundValuation(
    val navDate: LocalDate?,
    val officialNav: Money,
    val officialEstimate: Money?,
    val officialEstimatePercent: Double?,
    val selfEstimate: Money?,
    val selfEstimatePercent: Double?,
    val constituentCoverage: Double,
)
