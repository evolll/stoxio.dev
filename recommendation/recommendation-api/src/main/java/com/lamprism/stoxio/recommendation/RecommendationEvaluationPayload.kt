package com.lamprism.stoxio.recommendation

/**
 * Independently updated forward evaluations for one recommendation edition.
 *
 * @author RollW
 */
data class RecommendationEvaluationPayload(
    override val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val evaluations: List<RecommendationEvaluationSnapshot> = emptyList(),
) : VersionedRecommendationPayload {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
