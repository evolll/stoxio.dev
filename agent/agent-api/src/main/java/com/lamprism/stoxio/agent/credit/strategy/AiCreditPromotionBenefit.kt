package com.lamprism.stoxio.agent.credit.strategy

/**
 * Fixed promotion effects. Discount is expressed in basis points: 10,000 means 100 percent.
 *
 * @author RollW
 */
data class AiCreditPromotionBenefit(
    val bonusMicros: Long = 0L,
    val discountBasisPoints: Int = 0,
)
