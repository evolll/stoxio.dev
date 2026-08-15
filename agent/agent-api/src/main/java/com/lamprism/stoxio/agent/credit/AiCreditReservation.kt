package com.lamprism.stoxio.agent.credit

/**
 * Durable authorization for one provider model request.
 *
 * @author RollW
 */
data class AiCreditReservation(
    val id: Long,
    val userId: Long,
    val reservedMicros: Long,
)
