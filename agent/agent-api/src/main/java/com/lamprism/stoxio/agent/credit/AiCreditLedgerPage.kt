package com.lamprism.stoxio.agent.credit

/**
 * A bounded, cursor-based page of AI credit ledger entries.
 *
 * @author RollW
 */
data class AiCreditLedgerPage(
    val entries: List<AiCreditLedgerEntry>,
    val nextCursor: String?,
)
