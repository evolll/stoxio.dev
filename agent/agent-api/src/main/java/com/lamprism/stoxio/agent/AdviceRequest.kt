package com.lamprism.stoxio.agent

/**
 * Request to the investment advisor. memoryId scopes chat memory and durable user memory to one
 * user so multi-user deployments never share context.
 *
 * @author RollW
 */
data class AdviceRequest(
    val userId: Long,
    val question: String,
)
