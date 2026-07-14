package com.lamprism.stoxio.server.web.controller.recommendation.model

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationResultSet
import com.lamprism.stoxio.recommendation.RecommendationResultSet
import com.lamprism.stoxio.recommendation.RecommendationViewMode
import java.time.LocalDate

/**
 * Web projection of one published recommendation list.
 *
 * @author RollW
 */
data class RecommendationListView(
    val instrumentType: InstrumentType,
    val horizon: AnalysisHorizon,
    val dataDate: LocalDate,
    val modelVersion: String,
    val view: RecommendationViewMode,
    val stateGeneration: Long,
    val editionResourceId: String?,
    val candidates: List<RecommendationCandidateView>,
) {
    companion object {
        @JvmStatic
        fun from(result: RecommendationResultSet): RecommendationListView = RecommendationListView(
            instrumentType = result.instrumentType,
            horizon = result.horizon,
            dataDate = result.dataDate,
            modelVersion = result.modelVersion,
            view = RecommendationViewMode.BASE,
            stateGeneration = result.stateGeneration,
            editionResourceId = result.editionResourceId,
            candidates = result.candidates.map(RecommendationCandidateView::from),
        )

        @JvmStatic
        fun from(result: PersonalizedRecommendationResultSet): RecommendationListView = RecommendationListView(
            instrumentType = result.instrumentType,
            horizon = result.horizon,
            dataDate = result.dataDate,
            modelVersion = result.modelVersion,
            view = RecommendationViewMode.PERSONALIZED,
            stateGeneration = result.stateGeneration,
            editionResourceId = null,
            candidates = result.candidates.map(RecommendationCandidateView::from),
        )
    }
}
