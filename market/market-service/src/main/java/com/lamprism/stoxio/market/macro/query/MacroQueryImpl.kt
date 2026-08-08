package com.lamprism.stoxio.market.macro.query

import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroQuery
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.collector.MacroCollectorRegistry
import com.lamprism.stoxio.market.macro.collector.MacroDataRefresher
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import org.springframework.stereotype.Service

/**
 * Read-side macroeconomic data API backed by persisted data.
 *
 * @author RollW
 */
@Service
class MacroQueryImpl(
    private val macroDataRepository: MacroDataRepository,
    private val macroCollectorRegistry: MacroCollectorRegistry,
    private val macroDataRefresher: MacroDataRefresher,
) : MacroQuery {

    override fun latestValue(region: MacroRegion, indicator: MacroIndicator): MacroDataPoint? {
        macroDataRepository.latestByIndicator(region, indicator)?.let { return it.toMacroDataPoint() }
        refreshMissing(region, indicator)
        return macroDataRepository.latestByIndicator(region, indicator)?.toMacroDataPoint()
    }

    override fun history(region: MacroRegion, indicator: MacroIndicator, limit: Int): List<MacroDataPoint> {
        val stored = macroDataRepository.historyByIndicator(region, indicator, limit)
        val expectedCount = limit.coerceAtMost(MacroRecentWindow.limitFor(indicator))
        if (stored.size >= expectedCount) {
            return stored.map { entity -> entity.toMacroDataPoint() }
        }
        refreshMissing(region, indicator)
        return macroDataRepository.historyByIndicator(region, indicator, limit)
            .map { entity -> entity.toMacroDataPoint() }
    }

    override fun allLatest(region: MacroRegion): List<MacroDataPoint> {
        val stored = macroDataRepository.latestByRegion(region)
        val storedIndicators = stored.mapTo(hashSetOf()) { entity -> MacroIndicator.of(entity.indicator) }
        macroCollectorRegistry.indicators(region)
            .filterNot(storedIndicators::contains)
            .forEach { indicator -> refreshMissing(region, indicator) }
        return macroDataRepository.latestByRegion(region).map { entity -> entity.toMacroDataPoint() }
    }

    private fun refreshMissing(region: MacroRegion, indicator: MacroIndicator) {
        runCatching { macroDataRefresher.refresh(region, indicator) }
    }
}
