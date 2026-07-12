package com.lamprism.stoxio.agent.model

/**
 * Credit costs for one thousand input and output tokens.
 *
 * @author RollW
 */
data class AiModelPricing(
    val inputCreditCostPer1k: Int = 0,
    val outputCreditCostPer1k: Int = 0,
)
