package com.lamprism.stoxio.server.web.controller.credit.model

import com.lamprism.stoxio.agent.credit.AiCreditAccountingMode
import com.lamprism.stoxio.agent.credit.AiCreditAmount
import com.lamprism.stoxio.agent.credit.AiCreditPolicy

/**
 * Complete operator policy update. This is an HTTP boundary type, not a domain value object.
 *
 * @author RollW
 */
data class AiCreditPolicyRequest(
    val accountingMode: AiCreditAccountingMode,
    val purchaseEnabled: Boolean,
    val refundEnabled: Boolean,
    val manualGrantEnabled: Boolean,
    val scheduledTaskChargingEnabled: Boolean,
    val reservationExpirySeconds: Long,
    val lowBalanceCredits: String,
) {

    fun toPolicy(): AiCreditPolicy = AiCreditPolicy(
        accountingMode = accountingMode,
        purchaseEnabled = purchaseEnabled,
        refundEnabled = refundEnabled,
        manualGrantEnabled = manualGrantEnabled,
        scheduledTaskChargingEnabled = scheduledTaskChargingEnabled,
        reservationExpirySeconds = reservationExpirySeconds,
        lowBalanceThresholdMicros = AiCreditAmount.parse(lowBalanceCredits),
    )
}
