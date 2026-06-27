package com.lamprism.stoxio.portfolio.transaction

/**
 * Read access to a user's transaction history. Returns domain models, not persistence entities.
 *
 * @author RollW
 */
interface TransactionProvider {

    /**
     * Lists every transaction for [userId], oldest first.
     */
    fun listTransactions(userId: Long): List<TransactionRecord>
}
