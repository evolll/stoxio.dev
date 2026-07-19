package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.market.config.MarketSourceHealth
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
    private val healthMonitor: MarketSourceHealth,
) {

    /**
     * Returns the first registered collector that supports [indicator] in [region], or null when
     * none does. This keeps unsupported region/indicator pairs visible to the scheduler without fabricating data.
     */
    fun collectorFor(region: MacroRegion, indicator: MacroIndicator): MacroCollector? =
        collectors.firstOrNull { it.supports(region, indicator) && healthMonitor.isHealthy(healthKeyOf(it)) }

    fun indicators(region: MacroRegion): Set<MacroIndicator> {
        return collectors
            .flatMap { collector -> collector.indicators(region) }
            .toSet()
    }

    companion object {
        fun healthKeyOf(collector: MacroCollector): String = "$HEALTH_SCOPE:${collector.sourceName}"

        private const val HEALTH_SCOPE = "macro"
    }
}
