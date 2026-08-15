package com.lamprism.stoxio.agent.credit

/**
 * Releases abandoned provider request authorizations in bounded batches.
 *
 * @author RollW
 */
interface AiCreditReservationRecovery {

    fun releaseExpired(limit: Int): Int
}
