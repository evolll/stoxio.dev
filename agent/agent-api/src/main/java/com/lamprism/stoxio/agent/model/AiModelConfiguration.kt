package com.lamprism.stoxio.agent.model

/**
 * Public configuration of a cataloged AI model. Secrets are managed separately.
 *
 * @author RollW
 */
data class AiModelConfiguration(
    val labels: Map<String, String>,
    val connection: AiModelConnection,
    val execution: AiModelExecution,
    val pricing: AiModelPricing,
    val enabled: Boolean,
)
