package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.persistence.MacroDataEntity.Companion.toEntity
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import org.springframework.stereotype.Component

/**
 * Fetches and persists one macroeconomic series through its configured source fallback chain.
 *
 * @author RollW
 */
@Component
class MacroDataRefresher(
    private val collectorRegistry: MacroCollectorRegistry,
    private val macroDataRepository: MacroDataRepository,
    private val healthMonitor: MarketSourceHealth,
) {

    fun refresh(region: MacroRegion, indicator: MacroIndicator): List<MacroDataPoint> {
        val collector = collectorRegistry.collectorFor(region, indicator) ?: return emptyList()
        val healthKey = MacroCollectorRegistry.healthKeyOf(collector)
        val permit = healthMonitor.tryAcquire(healthKey) ?: return emptyList()
        val points = runCatching { collector.fetch(region, indicator, permit.requestContext) }
            .onSuccess { healthMonitor.recordSuccess(permit) }
            .getOrElse { cause ->
                healthMonitor.recordFailure(permit)
                throw cause
            }
        points.forEach { point -> macroDataRepository.saveMacroData(point.toEntity()) }
        return points
    }
}
