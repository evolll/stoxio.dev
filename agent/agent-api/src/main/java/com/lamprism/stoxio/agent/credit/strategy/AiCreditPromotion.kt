package com.lamprism.stoxio.agent.credit.strategy

import java.time.Instant

/**
 * One composable, time-bounded commercial promotion.
 *
 * @author RollW
 */
data class AiCreditPromotion(
    val resourceId: String,
    val enabled: Boolean,
    val priority: Int,
    val condition: AiCreditPromotionCondition,
    val benefit: AiCreditPromotionBenefit,
    val startsAt: Instant? = null,
    val endsAt: Instant? = null,
)
