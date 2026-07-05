package com.lamprism.stoxio.market.fund

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * A fund's valuation from two independent angles, so a user can compare them.
 *
 * The published figures come from the configured upstream source: [publishedNav] is the last
 * published unit net value and [upstreamEstimate] is the upstream intraday estimate. The
 * self-computed figures are derived here from the live prices of the fund's disclosed constituents:
 * [selfEstimate] applies the constituent-weighted intraday move to [publishedNav]. The two estimates rarely match exactly
 * because disclosed constituents lag and exclude bonds and cash, which is precisely why both are shown.
 *
 * @param navDate the date [publishedNav] was published
 * @param publishedNav the last published unit net value
 * @param upstreamEstimate the upstream intraday NAV estimate, when published
 * @param upstreamEstimatePercent the upstream estimated change percent versus the last NAV
 * @param selfEstimate the constituent-weighted NAV estimate, when constituents are available
 * @param selfEstimatePercent the constituent-weighted estimated change percent
 * @param constituentCoverage the share of net value covered by the disclosed constituents used in
 *        the self estimate, as a percent, so the UI can convey how complete the estimate is
 *
 * @author RollW
 */
data class FundValuation(
    val navDate: LocalDate?,
    val publishedNav: Money,
    val upstreamEstimate: Money?,
    val upstreamEstimatePercent: Double?,
    val selfEstimate: Money?,
    val selfEstimatePercent: Double?,
    val constituentCoverage: Double,
)
