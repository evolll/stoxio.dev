package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.FundValuation
import java.time.LocalDate

/**
 * A fund's valuation shown two ways: EastMoney's official last NAV and intraday estimate, plus a
 * self-computed constituent-weighted estimate. [constituentCoverage] tells the user how much of the
 * fund's net value the self estimate is based on.
 *
 * @author RollW
 */
data class FundValuationView(
    val navDate: LocalDate?,
    val officialNav: Money,
    val officialEstimate: Money?,
    val officialEstimatePercent: Double?,
    val selfEstimate: Money?,
    val selfEstimatePercent: Double?,
    val constituentCoverage: Double,
) {
    companion object {

        @JvmStatic
        fun from(valuation: FundValuation): FundValuationView = FundValuationView(
            navDate = valuation.navDate,
            officialNav = valuation.officialNav,
            officialEstimate = valuation.officialEstimate,
            officialEstimatePercent = valuation.officialEstimatePercent,
            selfEstimate = valuation.selfEstimate,
            selfEstimatePercent = valuation.selfEstimatePercent,
            constituentCoverage = valuation.constituentCoverage,
        )
    }
}
