package com.lamprism.stoxio.agent.credit.persistence

/**
 * Lifecycle state of a provider request authorization.
 *
 * @author RollW
 */
enum class AiCreditReservationState {
    HELD,
    SETTLED,
    RELEASED,
    EXPIRED,
}
