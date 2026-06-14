package com.lamprism.stoxio.market.macro

/**
 * Read-side macro-economic data API consumed by the REST layer and the agent tools.
 *
 * Reads come from persisted data rather than upstream sources so that callers stay fast and are
 * insulated from upstream outages; collection into storage is a separate concern.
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
