package com.lamprism.stoxio.agent.credit

/**
 * Authorizes, settles, and releases individual provider model requests.
 *
 * A null reservation means accounting is disabled for the active policy. Implementations raise
 * [AiCreditInsufficientException] when enforced accounting cannot reserve the request's maximum cost.
 *
 * @author RollW
 */
interface AiCreditRequestAccounting {

    fun reserve(request: AiCreditRequest): AiCreditReservation?

    fun settle(reservation: AiCreditReservation, inputTokens: Long, outputTokens: Long)

    fun release(reservation: AiCreditReservation)
}
