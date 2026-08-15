package com.lamprism.stoxio.agent.credit

import java.time.Instant

/**
 * One immutable, user-visible AI credit ledger record.
 *
 * @author RollW
 */
data class AiCreditLedgerEntry(
    val resourceId: String,
    val type: AiCreditLedgerEntryType,
    val amountMicros: Long,
    val description: String,
    val modelResourceId: String?,
    val inputTokens: Long?,
    val outputTokens: Long?,
    val createdAt: Instant,
)
