package com.lamprism.stoxio.market.instrument.recall

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.instrument.InstrumentRecallCandidate
import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion
import com.lamprism.stoxio.market.instrument.InstrumentRecallQuery
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Resolves bounded recall requests through ordered source fallbacks.
 *
 * @author RollW
 */
@Component
class InstrumentRecallQueryImpl(
    private val sources: List<InstrumentRecallSource>,
    private val instrumentRegistry: InstrumentRegistry,
    private val sourceHealth: MarketSourceHealth,
) : InstrumentRecallQuery {

    private val logger = LoggerFactory.getLogger(InstrumentRecallQueryImpl::class.java)
    private val cache: Cache<RecallCacheKey, List<InstrumentRecallCandidate>> = Caffeine.newBuilder()
        .maximumSize(MAXIMUM_CACHE_SIZE)
        .expireAfterWrite(Duration.ofHours(CACHE_HOURS))
        .build()

    override fun recall(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
        limit: Int,
    ): List<InstrumentRecallCandidate> {
        require(limit in 1..MAX_RECALL_SIZE) {
            "Instrument recall limit is out of range."
        }
        val cacheKey = RecallCacheKey(type, region, criterion, limit)
        return cache.get(cacheKey) {
            recallUncached(type, region, criterion, limit)
        }
    }

    private fun recallUncached(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
        limit: Int,
    ): List<InstrumentRecallCandidate> {
        val supportedSources = sources
            .filter { source -> source.supports(type, region, criterion) }
            .sortedBy(InstrumentRecallSource::sourceName)
        for (source in supportedSources) {
            val permit = sourceHealth.tryAcquire(healthKeyOf(source)) ?: continue
            val candidates = runCatching {
                source.recall(type, region, criterion, limit, permit.requestContext)
            }.onFailure { cause ->
                val sourceFailure = cause as? InstrumentRecallSourceException
                sourceHealth.recordFailure(
                    permit,
                    sourceFailure?.failureKind ?: SourceFailureKind.TRANSIENT,
                )
                logger.warn(
                    "Instrument recall source {} failed for {} {} {}",
                    source.sourceName,
                    type,
                    region,
                    criterion,
                    cause,
                )
            }.getOrNull() ?: continue
            val selectedCandidates = candidates
                .distinctBy { candidate -> candidate.instrumentId.canonical }
                .take(limit)
            if (selectedCandidates.isEmpty()) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                continue
            }
            sourceHealth.recordSuccess(permit)
            selectedCandidates.forEach { candidate ->
                instrumentRegistry.recordObserved(candidate.instrumentId, candidate.name)
            }
            return selectedCandidates
        }
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun healthKeyOf(source: InstrumentRecallSource): String = "$HEALTH_SCOPE:${source.sourceName}"

    private data class RecallCacheKey(
        val type: InstrumentType,
        val region: Region,
        val criterion: InstrumentRecallCriterion,
        val limit: Int,
    )

    companion object {
        private const val MAX_RECALL_SIZE = 2_000
        private const val MAXIMUM_CACHE_SIZE = 32L
        private const val CACHE_HOURS = 6L
        private const val HEALTH_SCOPE = "instrument-recall"
    }
}
