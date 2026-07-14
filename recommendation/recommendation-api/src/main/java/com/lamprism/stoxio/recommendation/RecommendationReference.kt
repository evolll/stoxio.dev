package com.lamprism.stoxio.recommendation

/**
 * Stable edition or short-lived state reference passed between the UI and Agent.
 *
 * @author RollW
 */
data class RecommendationReference(
    val editionResourceId: String? = null,
    val stateGeneration: Long? = null,
    val instrumentId: String,
    val horizon: AnalysisHorizon,
) {
    init {
        require((editionResourceId != null) xor (stateGeneration != null)) {
            "Exactly one recommendation source reference is required."
        }
        require(editionResourceId == null || editionResourceId.isNotBlank()) {
            "Edition resource ID must not be blank."
        }
        require(instrumentId.isNotBlank()) {
            "Instrument ID must not be blank."
        }
        require(stateGeneration == null || stateGeneration > 0) {
            "State generation must be positive."
        }
    }
}
