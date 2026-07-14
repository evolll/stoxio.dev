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
    ): RecommendationEvaluationWriteStatus {
        require(editionResourceId.isNotBlank()) {
            "Edition resource ID must not be blank."
        }
        require(evaluation.maturityMonths in MATURITY_MONTHS) {
            "Unsupported recommendation evaluation maturity."
        }
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                return transactionTemplate.execute {
                    updateOnce(editionResourceId, evaluation)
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
        evaluation: RecommendationEvaluationSnapshot,
    ): RecommendationEvaluationWriteStatus {
        val edition = editionRepository.findByResourceId(editionResourceId)
            ?: return RecommendationEvaluationWriteStatus.NOT_FOUND
        val candidateExists = edition.snapshotPayload.candidates.any { candidate ->
            candidate.instrumentId == evaluation.instrumentId && candidate.horizon == evaluation.horizon
        }
        if (!candidateExists) {
            return RecommendationEvaluationWriteStatus.CANDIDATE_NOT_FOUND
        }
        edition.evaluationPayload = evaluationMerger.merge(edition.evaluationPayload, evaluation)
        editionRepository.saveAndFlush(edition)
        return RecommendationEvaluationWriteStatus.UPDATED
    }

    companion object {
        private const val MAX_ATTEMPTS = 3
        private val MATURITY_MONTHS = setOf(1, 3, 6, 12, 24, 36)
    }
}
