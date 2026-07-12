package com.lamprism.stoxio.agent.model

/**
 * Runtime settings that affect a model invocation.
 *
 * @author RollW
 */
data class AiModelExecution(
    val contextWindow: Int = 128000,
    val reasoningEffort: String? = null,
)
