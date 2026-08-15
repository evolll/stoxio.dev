package com.lamprism.stoxio.agent.credit

/**
 * Immutable billing snapshot for one provider model request.
 *
 * @author RollW
 */
data class AiCreditRequest(
    val userId: Long,
    val invocationId: String,
    val requestSequence: Int,
    val source: AiCreditInvocationSource,
    val modelResourceId: String,
    val maximumInputTokens: Int,
    val maximumOutputTokens: Int,
    val inputCreditMicrosPer1k: Long,
    val outputCreditMicrosPer1k: Long,
) {

    init {
        require(userId > 0) { "User ID must be positive." }
        require(invocationId.isNotBlank()) { "Invocation ID must not be blank." }
        require(requestSequence > 0) { "Request sequence must be positive." }
        require(modelResourceId.isNotBlank()) { "Model resource ID must not be blank." }
        require(maximumInputTokens >= 0) { "Maximum input tokens must not be negative." }
        require(maximumOutputTokens > 0) { "Maximum output tokens must be positive." }
        AiCreditAmount.requireNonNegative(inputCreditMicrosPer1k, "Input credit rate")
        AiCreditAmount.requireNonNegative(outputCreditMicrosPer1k, "Output credit rate")
    }

    fun maximumChargeMicros(): Long = AiCreditAmount.calculateChargeMicros(
        maximumInputTokens.toLong(),
        maximumOutputTokens.toLong(),
        inputCreditMicrosPer1k,
        outputCreditMicrosPer1k,
    )
}
