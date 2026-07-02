package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import org.springframework.stereotype.Component

/**
 * Resolves the [MacroCollector] beans that serve a (region, indicator) pair.
 *
 * Injecting every collector via Spring keeps source selection open for extension: a new region or
 * source registers as a bean and is picked up here without changing callers. Mirrors
 * NewsCollectorRegistry and CollectorRegistry.
 *
 * @author RollW
 */
@Component
class MacroCollectorRegistry(
    private val collectors: List<MacroCollector>,
    private val healthMonitor: SourceHealthMonitor,
) {

    /**
     * Returns the first registered collector that supports [indicator] in [region], or null when
     * none does (for example PMI in the US, which FRED does not provide here).
     */
    fun collectorFor(region: MacroRegion, indicator: MacroIndicator): MacroCollector? =
        collectors.firstOrNull { it.supports(region, indicator) && healthMonitor.isHealthy(healthKeyOf(it)) }

    companion object {
        fun healthKeyOf(collector: MacroCollector): String = "$HEALTH_SCOPE:${collector.sourceName}"

        private const val HEALTH_SCOPE = "macro"
    }
}
