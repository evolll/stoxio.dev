package com.lamprism.stoxio.agent.credit

/**
 * Identifies the product flow that initiated a model request.
 *
 * @author RollW
 */
enum class AiCreditInvocationSource {
    CHAT,
    ASK_USER,
    SCHEDULED_TASK,
}
