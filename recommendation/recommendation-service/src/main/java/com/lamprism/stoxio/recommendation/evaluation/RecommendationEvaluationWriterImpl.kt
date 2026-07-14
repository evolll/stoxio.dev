package com.lamprism.stoxio.recommendation.evaluation

import com.lamprism.stoxio.recommendation.RecommendationEvaluationSnapshot
import com.lamprism.stoxio.recommendation.persistence.RecommendationEditionRepository
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/**
 * Merges one forward outcome with bounded optimistic-lock retries.
 *
 * @author RollW
 */
@Component
class RecommendationEvaluationWriterImpl(
    private val editionRepository: RecommendationEditionRepository,
    private val transactionTemplate: TransactionTemplate,
) : RecommendationEvaluationWriter {

    private val evaluationMerger = RecommendationEvaluationMerger()

    override fun update(
        editionResourceId: String,
        evaluation: RecommendationEvaluationSnapshot,
    ): RecommendationEvaluationWriteStatus = updateAll(editionResourceId, listOf(evaluation))

    override fun updateAll(
        editionResourceId: String,
        evaluations: List<RecommendationEvaluationSnapshot>,
    ): RecommendationEvaluationWriteStatus {
        require(editionResourceId.isNotBlank()) {
            "Edition resource ID must not be blank."
        }
        require(evaluations.isNotEmpty()) {
            "At least one recommendation evaluation is required."
        }
        require(evaluations.all { evaluation -> evaluation.maturityMonths in MATURITY_MONTHS }) {
            "Unsupported recommendation evaluation maturity."
        }
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                return transactionTemplate.execute {
                    updateOnce(editionResourceId, evaluations)
                }
            } catch (_: OptimisticLockingFailureException) {
                if (attempt == MAX_ATTEMPTS - 1) {
                    return RecommendationEvaluationWriteStatus.CONCURRENT_UPDATE_FAILED
                }
            }
        }
        return RecommendationEvaluationWriteStatus.CONCURRENT_UPDATE_FAILED
    }

    private fun updateOnce(
        editionResourceId: String,
        evaluations: List<RecommendationEvaluationSnapshot>,
    ): RecommendationEvaluationWriteStatus {
        val edition = editionRepository.findByResourceId(editionResourceId)
            ?: return RecommendationEvaluationWriteStatus.NOT_FOUND
        val candidates = edition.snapshotPayload.candidates.mapTo(hashSetOf()) { candidate ->
            candidate.instrumentId to candidate.horizon
        }
        if (evaluations.any { evaluation -> (evaluation.instrumentId to evaluation.horizon) !in candidates }) {
            return RecommendationEvaluationWriteStatus.CANDIDATE_NOT_FOUND
        }
        val merged = evaluationMerger.mergeAll(edition.evaluationPayload, evaluations)
        if (merged == edition.evaluationPayload) {
            return RecommendationEvaluationWriteStatus.UNCHANGED
        }
        edition.evaluationPayload = merged
        editionRepository.saveAndFlush(edition)
        return RecommendationEvaluationWriteStatus.UPDATED
    }

    companion object {
        private const val MAX_ATTEMPTS = 3
        private val MATURITY_MONTHS = setOf(1, 3, 6, 12, 24, 36)
    }
}
