package com.lamprism.stoxio.recommendation

/**
 * Selects immutable base ranking or current-user ephemeral personalization.
 *
 * @author RollW
 */
enum class RecommendationViewMode {
    BASE,
    PERSONALIZED,
}
