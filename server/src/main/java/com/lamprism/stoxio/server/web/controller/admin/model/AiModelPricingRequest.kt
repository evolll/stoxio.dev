package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.credit.AiCreditAmount
import com.lamprism.stoxio.agent.model.AiModelPricing

/**
 * Exact decimal AI credit rates submitted by an administrator.
 *
 * @author RollW
 */
data class AiModelPricingRequest(
    val inputCreditsPer1k: String,
    val outputCreditsPer1k: String,
) {

    fun toPricing(): AiModelPricing = AiModelPricing(
        inputCreditMicrosPer1k = parseRate(inputCreditsPer1k, "Input credit rate"),
        outputCreditMicrosPer1k = parseRate(outputCreditsPer1k, "Output credit rate"),
    )

    private fun parseRate(value: String, name: String): Long =
        AiCreditAmount.requireNonNegative(AiCreditAmount.parse(value), name)
}
