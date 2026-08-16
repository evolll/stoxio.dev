package com.lamprism.stoxio.server.web.controller.credit.model

import com.lamprism.stoxio.agent.credit.AiCreditAmount
import com.lamprism.stoxio.agent.credit.AiCreditLedgerEntry
import com.lamprism.stoxio.agent.credit.AiCreditLedgerEntryType
import java.time.Instant

/**
 * One user-visible credit ledger entry.
 *
 * @author RollW
 */
data class AiCreditLedgerEntryView(
    val resourceId: String,
    val type: String,
    val amountCredits: String,
    val description: String,
    val modelResourceId: String?,
    val inputTokens: Long?,
    val outputTokens: Long?,
    val createdAt: Instant,
) {

    companion object {

        fun from(entry: AiCreditLedgerEntry): AiCreditLedgerEntryView = from(entry, false)

        fun from(entry: AiCreditLedgerEntry, redactManualGrantReason: Boolean): AiCreditLedgerEntryView {
            val description = if (redactManualGrantReason && entry.type == AiCreditLedgerEntryType.MANUAL_GRANT) {
                "Manual credit grant"
            } else {
                entry.description
            }
            return AiCreditLedgerEntryView(
                resourceId = entry.resourceId,
                type = entry.type.name,
                amountCredits = AiCreditAmount.format(entry.amountMicros),
                description = description,
                modelResourceId = entry.modelResourceId,
                inputTokens = entry.inputTokens,
                outputTokens = entry.outputTokens,
                createdAt = entry.createdAt,
            )
        }
    }
}
