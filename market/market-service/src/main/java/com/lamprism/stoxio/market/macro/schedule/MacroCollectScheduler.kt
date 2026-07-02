package com.lamprism.stoxio.market.macro.schedule

import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.collector.MacroCollectorRegistry
import com.lamprism.stoxio.market.macro.persistence.MacroDataEntity.Companion.toEntity
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/**
 * Periodically refreshes stored macroeconomic data for every configured region and indicator.
 *
 * Each (region, indicator) pair is routed through [MacroCollectorRegistry] to the source that serves
 * it (EastMoney for China, FRED for the United States); pairs no source supports are skipped. 
 *
 * @author RollW
 */
@Service
class MacroCollectScheduler(
    private val macroCollectorRegistry: MacroCollectorRegistry,
    private val macroDataRepository: MacroDataRepository,
    private val healthMonitor: SourceHealthMonitor,
) {

    private val logger = LoggerFactory.getLogger(MacroCollectScheduler::class.java)

    // Deliberately NOT @Transactional: it makes blocking upstream calls (collector.fetch) for every
    // region/indicator pair, so one transaction around the whole run would pin a JDBC connection for
    // its entire duration. Each store() save commits on its own. Mirrors MarketCollectScheduler.
    @Scheduled(cron = "0 0 6 * * ?", zone = "Asia/Shanghai")
    fun collect() {
        val pairs = DEFAULT_REGIONS.flatMap { region ->
            DEFAULT_INDICATORS.map { region to it }
        }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = pairs,
            label = { (region, indicator) -> "macro $region/$indicator" },
        ) { (region, indicator) ->
            collectPair(region, indicator)
        }
    }

    private fun collectPair(region: MacroRegion, indicator: MacroIndicator) {
        val collector = macroCollectorRegistry.collectorFor(region, indicator) ?: return
        val healthKey = MacroCollectorRegistry.healthKeyOf(collector)
        val points = runCatching { collector.fetch(region, indicator) }
            .onSuccess { healthMonitor.recordSuccess(healthKey) }
            .getOrElse { cause ->
                healthMonitor.recordFailure(healthKey)
                throw cause
            }
        points.forEach { store(it) }
    }

    private fun store(point: MacroDataPoint) {
        macroDataRepository.saveMacroData(point.toEntity())
    }

    companion object {
        private val DEFAULT_REGIONS = MacroRegion.entries
        private val DEFAULT_INDICATORS = MacroIndicator.entries
    }
}
