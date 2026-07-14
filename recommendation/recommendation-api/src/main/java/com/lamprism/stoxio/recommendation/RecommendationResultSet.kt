package com.lamprism.stoxio.recommendation

import com.lamprism.stoxio.market.InstrumentType
import java.time.LocalDate

/**
 * Current published recommendation candidates for one type and horizon.
 *
 * @author RollW
 */
data class RecommendationResultSet(
    val instrumentType: InstrumentType,
    val horizon: AnalysisHorizon,
    val dataDate: LocalDate,
    val modelVersion: String,
    val stateGeneration: Long,
    val editionResourceId: String,
    val candidates: List<RecommendationCandidateSnapshot>,
)
