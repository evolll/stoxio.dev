package com.lamprism.stoxio.recommendation

/**
 * Replaceable current recommendation state stored for one instrument type.
 *
 * @author RollW
 */
data class RecommendationStatePayload(
    override val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val candidates: List<RecommendationCandidateSnapshot> = emptyList(),
) : VersionedRecommendationPayload {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
