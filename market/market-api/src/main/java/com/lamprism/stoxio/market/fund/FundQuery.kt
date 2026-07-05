package com.lamprism.stoxio.market.fund

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.composition.CompositionSnapshot

/**
 * Read-side API for fund-specific data that does not fit the generic quote/candle model: the latest
 * disclosed composition and a constituent-weighted valuation.
 *
 * Kept separate from [MarketQuery] because these reads only apply to funds and have their own
 * upstream endpoints (the fund archive pages), so the generic market read API stays type-agnostic.
 *
 * @author RollW
 */
interface FundQuery {

    /**
     * Returns the fund's display composition, or null when the fund has no stored disclosure.
     *
     * @param id the fund's instrument id (for example FUND.CN.161725 or ETF.CN.510300)
     */
    fun composition(id: InstrumentId): CompositionSnapshot?

    /**
     * Returns a valuation snapshot for the fund: the latest published NAV and upstream intraday
     * estimate, plus a NAV estimate computed from the live prices of the disclosed constituents.
     * Null when the fund's latest NAV is unavailable.
     *
     * @param id the fund's instrument id (for example FUND.CN.161725 or ETF.CN.510300)
     */
    fun valuation(id: InstrumentId): FundValuation?
}
