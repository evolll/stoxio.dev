package com.lamprism.stoxio.agent.model

/**
 * A model tier visible to end users. Exposes only the stable [resourceId] and the [tier]; the
 * backing model's provider, API key, and model name stay in the admin layer.
 *
 * @author RollW
 */
data class AiModelInfo(
    val resourceId: String,
    val tier: AiModelTier,
    val contextWindow: Int,
)
