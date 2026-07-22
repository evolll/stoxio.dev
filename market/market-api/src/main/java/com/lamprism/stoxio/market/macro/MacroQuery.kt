package com.lamprism.stoxio.market.macro

/**
 * Read-side macroeconomic data API consumed by the REST layer and the agent tools.
 *
 * Reads prefer persisted data. A missing requested series is collected on demand before the query
 * returns unavailable, while periodic freshness remains a separate scheduling concern.
 *
 * @author RollW
 */
interface MacroQuery {

    /**
     * Returns the most recent stored value for [indicator] in [region], or null if none is stored yet.
     */
    fun latestValue(region: MacroRegion, indicator: MacroIndicator): MacroDataPoint?

    /**
     * Returns up to [limit] most recent stored values for [indicator] in [region], oldest first.
     */
    fun history(region: MacroRegion, indicator: MacroIndicator, limit: Int): List<MacroDataPoint>

    /**
     * Returns the latest stored value for every indicator that has data in [region].
     */
    fun allLatest(region: MacroRegion): List<MacroDataPoint>
}
