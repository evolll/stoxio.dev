package com.lamprism.stoxio.server.web.controller.recommendation.model

import com.lamprism.stoxio.recommendation.RecommendationCandidateResult
import com.lamprism.stoxio.recommendation.RecommendationCandidateResultStatus

/**
 * Explicit candidate-reference resolution result for web clients.
 *
 * @author RollW
 */
data class RecommendationCandidateResultView(
    val status: RecommendationCandidateResultStatus,
    val candidate: RecommendationCandidateView? = null,
) {
    companion object {
        @JvmStatic
        fun from(result: RecommendationCandidateResult): RecommendationCandidateResultView =
            RecommendationCandidateResultView(
                status = result.status,
                candidate = result.candidate?.let(RecommendationCandidateView::from),
            )
    }
}
