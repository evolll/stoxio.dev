package com.lamprism.stoxio.agent.model

/**
 * Public configuration of a cataloged AI model. Secrets are managed separately.
 *
 * @author RollW
 */
data class AiModelConfiguration(
    val slug: String,
    val displayName: String,
    val provider: String,
    val baseUrl: String,
    val modelName: String,
    val contextWindow: Int,
    val enabled: Boolean,
)
