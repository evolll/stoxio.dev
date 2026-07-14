package com.lamprism.stoxio.recommendation.publication

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.RecommendationEditionSnapshotPayload
import com.lamprism.stoxio.recommendation.RecommendationStatePayload
import java.time.LocalDate

/**
 * Complete state and evidence prepared for one atomic publication.
 *
 * @author RollW
 */
data class RecommendationPublicationRequest(
    val instrumentType: InstrumentType,
    val generation: Long,
    val dataDate: LocalDate,
    val modelVersion: String,
    val statePayload: RecommendationStatePayload,
    val editionSnapshot: RecommendationEditionSnapshotPayload,
) {
    init {
        require(generation > 0) {
            "Recommendation generation must be positive."
        }
        require(modelVersion.isNotBlank()) {
            "Recommendation model version must not be blank."
        }
        require(editionSnapshot.model.modelVersion == modelVersion) {
            "Edition model version must match the publication model version."
        }
    }
}
