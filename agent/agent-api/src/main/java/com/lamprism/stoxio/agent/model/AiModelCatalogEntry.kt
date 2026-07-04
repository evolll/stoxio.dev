package com.lamprism.stoxio.agent.model

/**
 * A configured AI model catalog entry. Secrets are intentionally omitted from this read model.
 *
 * @author RollW
 */
data class AiModelCatalogEntry(
    val resourceId: String,
    val slug: String,
    val displayName: String,
    val provider: String,
    val baseUrl: String,
    val modelName: String,
    val tier: AiModelTier,
    val contextWindow: Int,
    val enabled: Boolean,
)
