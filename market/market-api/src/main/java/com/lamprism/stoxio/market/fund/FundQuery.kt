package com.lamprism.stoxio.market.fund

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery

/**
 * Read-side API for fund-specific data that does not fit the generic quote/candle model: the
 * disclosed constituent holdings and a constituent-weighted valuation.
 *
 * Kept separate from [MarketQuery] because these reads only apply to funds and have their own
 * upstream endpoints (the fund archive pages), so the generic market read API stays type-agnostic.
 *
 * @author RollW
 */
interface FundQuery {

    /**
     * Returns the fund's most recently disclosed constituent holdings, ordered by weight descending.
     * Empty when the fund discloses none or the upstream is unavailable.
     *
     * @param id the fund's instrument id (for example FUND.CN.161725 or ETF.CN.510300)
     */
    fun holdings(id: InstrumentId): List<FundHolding>

    /**
     * Returns a valuation snapshot for the fund: the latest published NAV and upstream intraday
     * estimate, plus a NAV estimate computed from the live prices of the disclosed constituents.
     * Null when the fund's latest NAV is unavailable.
     *
     * @param id the fund's instrument id (for example FUND.CN.161725 or ETF.CN.510300)
     */
    fun valuation(id: InstrumentId): FundValuation?
}
