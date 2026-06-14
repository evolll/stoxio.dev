package com.lamprism.stoxio.market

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
     * @param fundCode the six-digit fund code (for example "161725")
     */
    fun holdings(fundCode: String): List<FundHolding>

    /**
     * Returns a valuation snapshot for the fund: the official latest NAV and intraday estimate from
     * EastMoney, plus a NAV estimate computed from the live prices of the disclosed constituents.
     * Both estimates are returned so the UI can show the official figure alongside the self-computed
     * one. Null when the fund's latest NAV is unavailable.
     *
     * @param fundCode the six-digit fund code (for example "161725")
     */
    fun valuation(fundCode: String): FundValuation?
}
