package com.lamprism.stoxio.agent.credit.strategy

import java.time.Instant

/**
 * Small, already-known user context supplied to the pure strategy evaluator.
 *
 * @author RollW
 */
data class AiCreditQuoteContext(
    val now: Instant,
    val firstPurchase: Boolean,
    val userRole: String?,
    val invitationCode: String?,
)
