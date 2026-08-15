package com.lamprism.stoxio.agent.credit

/**
 * Creates operator-authorized AI credit grants and their immutable ledger records.
 *
 * @author RollW
 */
interface AiCreditGrantor {

    fun grant(userId: Long, amountMicros: Long, reason: String, operatorUserId: Long): AiCreditBalance
}
