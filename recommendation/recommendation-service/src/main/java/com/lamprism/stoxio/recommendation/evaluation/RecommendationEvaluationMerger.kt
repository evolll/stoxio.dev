package com.lamprism.stoxio.recommendation.evaluation

import com.lamprism.stoxio.recommendation.RecommendationEvaluationPayload
import com.lamprism.stoxio.recommendation.RecommendationEvaluationSnapshot

/**
 * Deterministically replaces one candidate maturity result in an evaluation payload.
 *
 * @author RollW
 */
class RecommendationEvaluationMerger {

    fun merge(
        payload: RecommendationEvaluationPayload,
        evaluation: RecommendationEvaluationSnapshot,
    ): RecommendationEvaluationPayload {
        val retained = payload.evaluations.filterNot { existing ->
            existing.instrumentId == evaluation.instrumentId &&
                existing.horizon == evaluation.horizon &&
                existing.maturityMonths == evaluation.maturityMonths
        }
        return payload.copy(
            evaluations = (retained + evaluation).sortedWith(
                compareBy<RecommendationEvaluationSnapshot>(
                    { item -> item.instrumentId },
                    { item -> item.horizon.ordinal },
                    { item -> item.maturityMonths },
                ),
            ),
        )
    }
}
