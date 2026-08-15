package com.lamprism.stoxio.agent.model

/**
 * The internal configuration required to execute one model request.
 *
 * @author RollW
 */
data class AiModelRuntimeConfiguration(
    val connection: AiModelConnection,
    val execution: AiModelExecution,
    val pricing: AiModelPricing,
)
