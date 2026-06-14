package com.lamprism.stoxio.market.macro

/**
 * Service provider interface for fetching macro-economic data from one upstream source.
 *
 * Mirrors the news and market-data collector seams: each implementation talks to one concrete
 * upstream for one region (EastMoney for China, FRED for the United States) and advertises which
 * (region, indicator) pairs it serves through [supports]. Callers depend only on this interface, so
 * adding a region or source registers a new bean without touching them.
 *
 * @author RollW
 */
interface MacroCollector {

    /**
     * Whether this collector can serve [indicator] for [region].
     */
    fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean

    /**
     * Fetches recent data points for [indicator] in [region], newest first. Returns an empty list
     * when the upstream has no data; throws only on an upstream failure.
     */
    fun fetch(region: MacroRegion, indicator: MacroIndicator): List<MacroDataPoint>

    /**
     * Stable name of the upstream source, used for logging and diagnostics.
     */
    val sourceName: String
}
