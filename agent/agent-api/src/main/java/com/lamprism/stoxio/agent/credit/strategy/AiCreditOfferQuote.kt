package com.lamprism.stoxio.agent.credit.strategy

import com.lamprism.stoxio.common.Money

/**
 * Deterministic result of applying a strategy to one offer and one user context.
 *
 * @author RollW
 */
data class AiCreditOfferQuote(
    val offerResourceId: String,
    val offerType: AiCreditOfferType,
    val price: Money,
    val totalCreditsMicros: Long,
    val refundableCreditsMicros: Long,
    val appliedPromotionResourceIds: List<String>,
)
