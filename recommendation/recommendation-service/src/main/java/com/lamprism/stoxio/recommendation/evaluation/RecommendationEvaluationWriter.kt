package com.lamprism.stoxio.recommendation.evaluation

import com.lamprism.stoxio.recommendation.RecommendationEvaluationSnapshot

/**
 * Optimistic write boundary for independently matured forward evaluations.
 *
 * @author RollW
 */
interface RecommendationEvaluationWriter {
    fun update(
        editionResourceId: String,
        evaluation: RecommendationEvaluationSnapshot,
    ): RecommendationEvaluationWriteStatus

    fun updateAll(
        editionResourceId: String,
        evaluations: List<RecommendationEvaluationSnapshot>,
    ): RecommendationEvaluationWriteStatus
}
