package com.lamprism.stoxio.recommendation

import com.lamprism.stoxio.market.InstrumentType
import java.time.LocalDate

/**
 * Current state reranked for one user without persisting the derived result.
 *
 * @author RollW
 */
data class PersonalizedRecommendationResultSet(
    val instrumentType: InstrumentType,
    val horizon: AnalysisHorizon,
    val dataDate: LocalDate,
    val modelVersion: String,
    val stateGeneration: Long,
    val candidates: List<PersonalizedRecommendationCandidate>,
)
