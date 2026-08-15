package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.credit.AiCreditAmount
import com.lamprism.stoxio.agent.model.AiModelPricing

/**
 * Exact decimal AI credit rates returned to an administrator.
 *
 * @author RollW
 */
data class AiModelPricingView(
    val inputCreditsPer1k: String,
    val outputCreditsPer1k: String,
) {

    companion object {

        fun from(pricing: AiModelPricing): AiModelPricingView = AiModelPricingView(
            inputCreditsPer1k = AiCreditAmount.format(pricing.inputCreditMicrosPer1k),
            outputCreditsPer1k = AiCreditAmount.format(pricing.outputCreditMicrosPer1k),
        )
    }
}
