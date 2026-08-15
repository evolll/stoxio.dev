package com.lamprism.stoxio.agent.model

/**
 * Exact AI credit costs in microcredits for one thousand input and output tokens.
 *
 * @author RollW
 */
data class AiModelPricing(
    val inputCreditMicrosPer1k: Long = 0,
    val outputCreditMicrosPer1k: Long = 0,
)
