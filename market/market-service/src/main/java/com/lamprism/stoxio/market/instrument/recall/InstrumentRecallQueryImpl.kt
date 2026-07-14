package com.lamprism.stoxio.market.instrument.recall

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentRecallCandidate
import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion
import com.lamprism.stoxio.market.instrument.InstrumentRecallQuery
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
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
) : InstrumentRecallQuery {

    private val logger = LoggerFactory.getLogger(InstrumentRecallQueryImpl::class.java)

    override fun recall(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
        limit: Int,
    ): List<InstrumentRecallCandidate> {
        require(limit in 1..MAX_RECALL_SIZE) {
            "Instrument recall limit is out of range."
        }
        val supportedSources = sources
            .filter { source -> source.supports(type, region, criterion) }
            .sortedBy(InstrumentRecallSource::sourceName)
        for (source in supportedSources) {
            val candidates = runCatching {
                source.recall(type, region, criterion, limit)
            }.onFailure { cause ->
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
            selectedCandidates.forEach { candidate ->
                instrumentRegistry.recordObserved(candidate.instrumentId, candidate.name)
            }
            return selectedCandidates
        }
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val MAX_RECALL_SIZE = 2_000
    }
}
