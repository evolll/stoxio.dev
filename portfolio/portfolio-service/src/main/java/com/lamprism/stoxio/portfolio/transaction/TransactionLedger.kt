package com.lamprism.stoxio.portfolio.transaction

/**
 * Read-only transaction ledger for portfolio analysis use cases.
 *
 * @author RollW
 */
interface TransactionLedger {
    fun recordsOf(userId: Long): List<TransactionRecord>
}
