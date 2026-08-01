package com.lamprism.stoxio.server.web.controller.recommendation.model

import com.lamprism.stoxio.market.performance.PerformanceSnapshot
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationFactorSnapshot
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationCandidate

/**
 * Web projection of one ranked recommendation candidate.
 *
 * @author RollW
 */
data class RecommendationCandidateView(
    val instrumentId: String,
    val instrumentName: String,
    val category: String?,
    val horizon: AnalysisHorizon,
    val rank: Int,
    val score: Double,
    val recallReasons: List<RecommendationRecallReasonView>,
    val performance: PerformanceSnapshot,
    val factors: List<RecommendationFactorSnapshot>,
    val quality: RecommendationDataQualityView,
    val personalization: RecommendationPersonalizationView? = null,
) {
    companion object {
        @JvmStatic
        fun from(candidate: RecommendationCandidateSnapshot): RecommendationCandidateView = RecommendationCandidateView(
            instrumentId = candidate.instrumentId,
            instrumentName = candidate.instrumentName,
            category = candidate.category,
            horizon = candidate.horizon,
            rank = candidate.rank,
            score = candidate.score,
            recallReasons = candidate.recallReasons.map(RecommendationRecallReasonView::from),
            performance = candidate.performance,
            factors = candidate.factors,
            quality = RecommendationDataQualityView.from(candidate.quality),
        )

        @JvmStatic
        fun from(candidate: PersonalizedRecommendationCandidate): RecommendationCandidateView {
            val base = candidate.candidate
            return RecommendationCandidateView(
                instrumentId = base.instrumentId,
                instrumentName = base.instrumentName,
                category = base.category,
                horizon = base.horizon,
                rank = candidate.rank,
                score = candidate.score,
                recallReasons = base.recallReasons.map(RecommendationRecallReasonView::from),
                performance = base.performance,
                factors = base.factors,
                quality = RecommendationDataQualityView.from(base.quality),
                personalization = RecommendationPersonalizationView.from(candidate.personalization),
            )
        }
    }
}
