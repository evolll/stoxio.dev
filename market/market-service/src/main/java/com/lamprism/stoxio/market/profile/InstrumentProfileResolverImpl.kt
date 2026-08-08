package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.profile.collector.CollectedInstrumentProfile
import com.lamprism.stoxio.market.profile.collector.InstrumentProfileCandidateQuality
import com.lamprism.stoxio.market.profile.collector.InstrumentProfileChangeDetector
import com.lamprism.stoxio.market.profile.collector.InstrumentProfileCollector
import com.lamprism.stoxio.market.profile.collector.InstrumentProfileCollectorRegistry
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Repository-first profile resolver with on-demand collection for first reads.
 *
 * @author RollW
 */
@Service
class InstrumentProfileResolverImpl(
    private val instrumentProfileProvider: InstrumentProfileProvider,
    private val collectorRegistry: InstrumentProfileCollectorRegistry,
    private val changeDetector: InstrumentProfileChangeDetector,
    private val clock: Clock,
    private val healthMonitor: MarketSourceHealth,
) : InstrumentProfileResolver {

    private val logger = LoggerFactory.getLogger(InstrumentProfileResolverImpl::class.java)

    override fun resolveEffective(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
        date: LocalDate,
    ): InstrumentProfile? {
        val stored = instrumentProfileProvider.findEffective(instrumentId, type, date)
        if (stored != null) {
            return stored
        }
        collect(instrumentId, type)
        return instrumentProfileProvider.findEffective(instrumentId, type, date)
    }

    override fun resolveEffective(
        instrumentId: InstrumentId,
        date: LocalDate,
    ): List<InstrumentProfile> {
        for (type in InstrumentProfileType.values()) {
            resolveEffective(instrumentId, type, date)
        }
        return instrumentProfileProvider.findEffective(instrumentId, date)
    }

    override fun resolveLatest(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
    ): InstrumentProfile? {
        val stored = instrumentProfileProvider.findLatest(instrumentId, type)
        if (stored != null) {
            return stored
        }
        collect(instrumentId, type)
        return instrumentProfileProvider.findLatest(instrumentId, type)
    }

    override fun resolveLatest(instrumentId: InstrumentId): List<InstrumentProfile> {
        for (type in InstrumentProfileType.values()) {
            resolveLatest(instrumentId, type)
        }
        return instrumentProfileProvider.findLatest(instrumentId)
    }

    private fun collect(instrumentId: InstrumentId, type: InstrumentProfileType) {
        val collectors = collectorRegistry.collectors(instrumentId, type)
        if (collectors.isEmpty()) {
            return
        }
        val collectedDate = MarketRegion.tradeDateOf(instrumentId.region, Instant.now(clock))
        var fallback: CollectedInstrumentProfile? = null
        for (collector in collectors) {
            val healthKey = InstrumentProfileCollector.healthKeyOf(collector)
            val permit = healthMonitor.tryAcquire(healthKey) ?: continue
            val collection = runCatching {
                collector.collect(instrumentId, type, collectedDate, permit.requestContext)
            }.onFailure { cause ->
                healthMonitor.recordFailure(permit)
                logger.info(
                    "On-demand profile source {} skipped for {} {}: {}",
                    collector.sourceName,
                    type,
                    instrumentId.canonical,
                    cause.message,
                )
            }
            val candidate = collection.getOrNull()
            if (candidate == null) {
                if (collection.isSuccess) {
                    healthMonitor.recordFailure(permit)
                }
                continue
            }
            healthMonitor.recordSuccess(permit)
            if (!InstrumentProfileCandidateQuality.isActionable(candidate)) {
                fallback = candidate
                continue
            }
            changeDetector.saveIfChanged(instrumentId, candidate)
            return
        }
        fallback?.let { candidate -> changeDetector.saveIfChanged(instrumentId, candidate) }
    }
}
