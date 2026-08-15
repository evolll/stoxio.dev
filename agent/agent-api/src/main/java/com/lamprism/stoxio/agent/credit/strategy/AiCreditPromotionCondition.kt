package com.lamprism.stoxio.agent.credit.strategy

/**
 * A bounded, serializable predicate used by one promotion.
 *
 * @author RollW
 */
data class AiCreditPromotionCondition(
    val type: AiCreditPromotionConditionType,
    val value: String? = null,
)
