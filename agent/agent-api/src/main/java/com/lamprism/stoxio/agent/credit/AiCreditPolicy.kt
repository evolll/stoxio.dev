package com.lamprism.stoxio.agent.credit

/**
 * Operator-controlled runtime policy for AI credit features.
 *
 * @author RollW
 */
data class AiCreditPolicy(
    val accountingMode: AiCreditAccountingMode,
    val purchaseEnabled: Boolean,
    val refundEnabled: Boolean,
    val manualGrantEnabled: Boolean,
    val scheduledTaskChargingEnabled: Boolean,
    val reservationExpirySeconds: Long,
    val lowBalanceThresholdMicros: Long,
)
