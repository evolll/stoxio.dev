package com.lamprism.stoxio.agent.context

/**
 * Stable user profile values provided to the model.
 *
 * @author RollW
 */
data class UserProfileSnapshot(
    val displayCurrency: String? = null,
    val language: String? = null,
)
