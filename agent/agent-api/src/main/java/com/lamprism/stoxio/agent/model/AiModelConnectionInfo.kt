package com.lamprism.stoxio.agent.model

/**
 * The non-secret portion of a model connection shown to administrators.
 *
 * @author RollW
 */
data class AiModelConnectionInfo(
    val provider: String,
    val baseUrl: String,
    val modelName: String,
)
