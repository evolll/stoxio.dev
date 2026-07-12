package com.lamprism.stoxio.agent.model

/**
 * A configured AI model catalog entry. Secrets are intentionally omitted from this read model.
 *
 * @author RollW
 */
data class AiModelCatalogEntry(
    val resourceId: String,
    val order: Int,
    val isDefault: Boolean,
    val enabled: Boolean,
    val labels: Map<String, String>,
    val connection: AiModelConnectionInfo,
    val execution: AiModelExecution,
    val pricing: AiModelPricing,
)
