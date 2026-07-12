package com.lamprism.stoxio.agent.model

/**
 * Connection settings for an OpenAI-compatible model endpoint.
 *
 * @author RollW
 */
data class AiModelConnection(
    val provider: String = "openai",
    val baseUrl: String = "",
    val apiKey: String? = null,
    val modelName: String = "",
)
