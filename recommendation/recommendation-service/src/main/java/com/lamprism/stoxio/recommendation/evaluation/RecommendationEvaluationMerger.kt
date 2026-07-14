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
    ): RecommendationEvaluationPayload = mergeAll(payload, listOf(evaluation))

    fun mergeAll(
        payload: RecommendationEvaluationPayload,
        evaluations: List<RecommendationEvaluationSnapshot>,
    ): RecommendationEvaluationPayload {
        val merged = LinkedHashMap<EvaluationKey, RecommendationEvaluationSnapshot>()
        payload.evaluations.forEach { evaluation -> merged[EvaluationKey.from(evaluation)] = evaluation }
        evaluations.forEach { evaluation -> merged[EvaluationKey.from(evaluation)] = evaluation }
        return payload.copy(
            evaluations = merged.values.sortedWith(
                compareBy<RecommendationEvaluationSnapshot>(
                    { item -> item.instrumentId },
                    { item -> item.horizon.ordinal },
                    { item -> item.maturityMonths },
                ),
            ),
        )
    }

    private data class EvaluationKey(
        val instrumentId: String,
        val horizonOrdinal: Int,
        val maturityMonths: Int,
    ) {
        companion object {
            fun from(evaluation: RecommendationEvaluationSnapshot): EvaluationKey = EvaluationKey(
                instrumentId = evaluation.instrumentId,
                horizonOrdinal = evaluation.horizon.ordinal,
                maturityMonths = evaluation.maturityMonths,
            )
        }
    }
}
