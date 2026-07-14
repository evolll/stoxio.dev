package com.lamprism.stoxio.recommendation

/**
 * Immutable evidence stored for one published recommendation edition.
 *
 * @author RollW
 */
data class RecommendationEditionSnapshotPayload(
    override val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val contentHash: String = "",
    val model: RecommendationModelSnapshot = RecommendationModelSnapshot(),
    val candidates: List<RecommendationCandidateSnapshot> = emptyList(),
) : VersionedRecommendationPayload {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
