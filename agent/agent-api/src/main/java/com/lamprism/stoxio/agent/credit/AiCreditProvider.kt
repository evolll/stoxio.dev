package com.lamprism.stoxio.agent.credit

/**
 * Read access to a user's AI credit account and the active policy.
 *
 * @author RollW
 */
interface AiCreditProvider {

    fun balance(userId: Long): AiCreditBalance

    fun ledger(userId: Long, cursor: String?, limit: Int): AiCreditLedgerPage

    fun policy(): AiCreditPolicy
}
