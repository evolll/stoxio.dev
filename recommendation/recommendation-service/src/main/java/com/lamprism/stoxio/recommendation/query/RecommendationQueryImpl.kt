package com.lamprism.stoxio.recommendation.query

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationCandidateResult
import com.lamprism.stoxio.recommendation.RecommendationCandidateResultStatus
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationQuery
import com.lamprism.stoxio.recommendation.RecommendationReference
import com.lamprism.stoxio.recommendation.RecommendationResultSet
import com.lamprism.stoxio.recommendation.persistence.RecommendationEditionRepository
import com.lamprism.stoxio.recommendation.persistence.RecommendationStateRepository
import org.springframework.stereotype.Component

/**
 * Reads recommendation state and immutable editions without exposing persistence types.
 *
 * @author RollW
 */
@Component
class RecommendationQueryImpl(
    private val stateRepository: RecommendationStateRepository,
    private val editionRepository: RecommendationEditionRepository,
) : RecommendationQuery {

    override fun list(
        instrumentType: InstrumentType,
        horizon: AnalysisHorizon,
    ): RecommendationResultSet? {
        val state = stateRepository.findByInstrumentType(instrumentType) ?: return null
        val edition = editionRepository.findExact(instrumentType, state.dataDate, state.modelVersion) ?: return null
        return RecommendationResultSet(
            instrumentType = instrumentType,
            horizon = horizon,
            dataDate = state.dataDate,
            modelVersion = state.modelVersion,
            stateGeneration = state.generation,
            editionResourceId = edition.resourceId,
            candidates = edition.snapshotPayload.candidates
                .asSequence()
                .filter { candidate -> candidate.horizon == horizon }
                .sortedBy { candidate -> candidate.rank }
                .toList(),
        )
    }

    override fun get(reference: RecommendationReference): RecommendationCandidateResult {
        val instrumentType = parseInstrumentType(reference.instrumentId)
            ?: return result(RecommendationCandidateResultStatus.INVALID_REFERENCE)
        return if (reference.editionResourceId != null) {
            getFromEdition(reference, instrumentType)
        } else {
            getFromState(reference, instrumentType)
        }
    }

    private fun getFromEdition(
        reference: RecommendationReference,
        instrumentType: InstrumentType,
    ): RecommendationCandidateResult {
        val editionResourceId = requireNotNull(reference.editionResourceId)
        val edition = editionRepository.findByResourceId(editionResourceId)
            ?: return result(RecommendationCandidateResultStatus.NOT_FOUND)
        if (edition.instrumentType != instrumentType) {
            return result(RecommendationCandidateResultStatus.TYPE_MISMATCH)
        }
        return findCandidate(edition.snapshotPayload.candidates, reference)
    }

    private fun getFromState(
        reference: RecommendationReference,
        instrumentType: InstrumentType,
    ): RecommendationCandidateResult {
        val state = stateRepository.findByInstrumentType(instrumentType)
            ?: return result(RecommendationCandidateResultStatus.NOT_FOUND)
        if (state.generation != reference.stateGeneration) {
            return result(RecommendationCandidateResultStatus.STALE_REFERENCE)
        }
        return findCandidate(state.payload.candidates, reference)
    }

    private fun findCandidate(
        candidates: List<RecommendationCandidateSnapshot>,
        reference: RecommendationReference,
    ): RecommendationCandidateResult {
        val candidate = candidates.firstOrNull { item ->
            item.instrumentId == reference.instrumentId && item.horizon == reference.horizon
        } ?: return result(RecommendationCandidateResultStatus.NOT_FOUND)
        return RecommendationCandidateResult(RecommendationCandidateResultStatus.FOUND, candidate)
    }

    private fun parseInstrumentType(instrumentId: String): InstrumentType? =
        runCatching { InstrumentId.parse(instrumentId).type }.getOrNull()

    private fun result(status: RecommendationCandidateResultStatus): RecommendationCandidateResult =
        RecommendationCandidateResult(status)
}
