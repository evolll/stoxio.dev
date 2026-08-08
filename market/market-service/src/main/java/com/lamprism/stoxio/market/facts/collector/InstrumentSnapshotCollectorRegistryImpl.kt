package com.lamprism.stoxio.market.facts.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Source-health-aware fallback registry for instrument snapshot collection.
 *
 * @author RollW
 */
@Component
class InstrumentSnapshotCollectorRegistryImpl(
    private val collectors: List<InstrumentSnapshotCollector>,
    private val healthMonitor: MarketSourceHealth,
) : InstrumentSnapshotCollectorRegistry {

    private val logger = LoggerFactory.getLogger(InstrumentSnapshotCollectorRegistryImpl::class.java)

    override fun collect(instrumentId: InstrumentId, type: InstrumentSnapshotType): InstrumentSnapshot? {
        return collectAll(instrumentId, type).firstOrNull()
    }

    override fun collectAll(instrumentId: InstrumentId, type: InstrumentSnapshotType): List<InstrumentSnapshot> {
        for (collector in collectors) {
            if (!collector.supports(instrumentId, type)) {
                continue
            }
            val permit = healthMonitor.tryAcquire(healthKeyOf(collector)) ?: continue
            val result = runCatching {
                collector.collectAll(instrumentId, type, permit.requestContext)
            }
            if (result.isFailure) {
                healthMonitor.recordFailure(permit)
                logger.info(
                    "Instrument snapshot source {} skipped for {}: {}",
                    collector.sourceName,
                    instrumentId.canonical,
                    result.exceptionOrNull()?.message,
                )
                continue
            }
            val snapshots = result.getOrDefault(emptyList())
            if (snapshots.isEmpty()) {
                healthMonitor.recordFailure(permit)
                continue
            }
            healthMonitor.recordSuccess(permit)
            return snapshots
        }
        return emptyList()
    }

    private fun healthKeyOf(collector: InstrumentSnapshotCollector): String = "facts:${collector.sourceName}"
}
