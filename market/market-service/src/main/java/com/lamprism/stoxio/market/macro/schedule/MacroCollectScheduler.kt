package com.lamprism.stoxio.market.macro.schedule

import com.lamprism.stoxio.common.data.ResourceIdGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.collector.MacroCollectorRegistry
import com.lamprism.stoxio.market.macro.persistence.MacroDataEntity.Companion.toEntity
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import com.lamprism.stoxio.market.macro.persistence.MacroDataResourceKind
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Periodically refreshes stored macro-economic data for every configured region and indicator.
 *
 * Each (region, indicator) pair is routed through [MacroCollectorRegistry] to the source that serves
 * it (EastMoney for China, FRED for the United States); pairs no source supports are skipped. The
 * collectors are pure fetchers, so the scheduler owns persistence — it generates the resource id and
 * stores idempotently. Region and indicator sets are read at run time so a config change takes
 * effect without a redeploy.
 *
 * @author RollW
 */
@Service
class MacroCollectScheduler(
    private val macroCollectorRegistry: MacroCollectorRegistry,
    private val macroDataRepository: MacroDataRepository,
    private val resourceIdGenerator: ResourceIdGenerator,
    private val configProvider: ConfigProvider,
    private val macroConfigKeys: MacroConfigKeys,
) {

    private val logger = LoggerFactory.getLogger(MacroCollectScheduler::class.java)

    @Scheduled(cron = "\${market.macro.collect.cron:0 0 6 * * ?}")
    @Transactional
    fun collect() {
        val regions = configProvider[macroConfigKeys.regions, MacroConfigKeys.DEFAULT_REGIONS]
            .mapNotNull { resolveRegion(it) }
        val indicators = configProvider[macroConfigKeys.enabledIndicators, MacroConfigKeys.DEFAULT_INDICATORS]
            .mapNotNull { resolveIndicator(it) }
        val pairs = regions.flatMap { region -> indicators.map { region to it } }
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
        val points = collector.fetch(region, indicator)
        points.forEach { store(it) }
    }

    private fun store(point: MacroDataPoint) {
        // The resource id is generated here because the macro domain model has no natural identifier.
        val resourceId = resourceIdGenerator.nextId(MacroDataResourceKind)
        macroDataRepository.saveMacroData(point.toEntity(resourceId))
    }

    private fun resolveRegion(name: String): MacroRegion? =
        runCatching { MacroRegion.valueOf(name.trim().uppercase()) }
            .getOrElse {
                logger.warn("Ignoring unknown macro region {}", name)
                null
            }

    private fun resolveIndicator(name: String): MacroIndicator? =
        runCatching { MacroIndicator.valueOf(name.trim().uppercase()) }
            .getOrElse {
                logger.warn("Ignoring unknown macro indicator {}", name)
                null
            }
}
