package com.lamprism.stoxio.market.macro

import com.lamprism.stoxio.network.health.SourceRequestContext

/**
 * Service provider interface for fetching macroeconomic data from one upstream source.
 *
 * Mirrors the news and market-data collector seams: each implementation talks to one concrete
 * upstream for one region and advertises which (region, indicator) pairs it serves through [supports].
 * Callers depend only on this interface, so adding a region or source registers a new bean without
 * touching them.
 *
 * @author RollW
 */
interface MacroCollector {

    /**
     * Returns the concepts this collector can serve for [region].
     */
    fun indicators(region: MacroRegion): Set<MacroIndicator>

    /**
     * Whether this collector can serve [indicator] for [region].
     */
    fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean

    /**
     * Fetches recent data points for [indicator] in [region], newest first. Returns an empty list
     * when the upstream has no data; throws only on an upstream failure.
     */
    fun fetch(
        region: MacroRegion,
        indicator: MacroIndicator,
        context: SourceRequestContext? = null,
    ): List<MacroDataPoint>

    /**
     * Stable name of the upstream source, used for logging and diagnostics.
     */
    val sourceName: String
}
