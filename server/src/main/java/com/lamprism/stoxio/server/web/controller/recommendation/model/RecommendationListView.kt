package com.lamprism.stoxio.server.web.controller.recommendation.model

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationResultSet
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
    val stateGeneration: Long,
    val editionResourceId: String,
    val candidates: List<RecommendationCandidateView>,
) {
    companion object {
        @JvmStatic
        fun from(result: RecommendationResultSet): RecommendationListView = RecommendationListView(
            instrumentType = result.instrumentType,
            horizon = result.horizon,
            dataDate = result.dataDate,
            modelVersion = result.modelVersion,
            stateGeneration = result.stateGeneration,
            editionResourceId = result.editionResourceId,
            candidates = result.candidates.map(RecommendationCandidateView::from),
        )
    }
}
