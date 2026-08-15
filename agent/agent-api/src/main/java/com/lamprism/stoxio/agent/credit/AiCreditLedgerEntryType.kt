package com.lamprism.stoxio.agent.credit

/**
 * Immutable business causes that can change a user's AI credit balance.
 *
 * @author RollW
 */
enum class AiCreditLedgerEntryType {
    MANUAL_GRANT,
    PURCHASE_GRANT,
    MODEL_USAGE,
    REFUND,
}
