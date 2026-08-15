package com.lamprism.stoxio.agent.credit

/**
 * Materialized balance for one user's AI credit account.
 *
 * @author RollW
 */
data class AiCreditBalance(
    val availableMicros: Long,
    val reservedMicros: Long,
    val refundableMicros: Long,
)
