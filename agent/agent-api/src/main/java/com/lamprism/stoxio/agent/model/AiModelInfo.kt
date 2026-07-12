package com.lamprism.stoxio.agent.model

/**
 * A model profile visible to end users. The backing model's provider, API key, and model name stay
 * in the admin layer.
 *
 * @author RollW
 */
data class AiModelInfo(
    val resourceId: String,
    val order: Int,
    val isDefault: Boolean,
    val labels: Map<String, String>,
    val contextWindow: Int,
)
