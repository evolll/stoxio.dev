package com.lamprism.stoxio.server.web.controller.credit.model

import com.lamprism.stoxio.agent.credit.AiCreditAmount
import com.lamprism.stoxio.agent.credit.AiCreditPolicy

/**
 * Operator-facing policy representation with exact threshold text.
 *
 * @author RollW
 */
data class AiCreditPolicyView(
    val accountingMode: String,
    val purchaseEnabled: Boolean,
    val refundEnabled: Boolean,
    val manualGrantEnabled: Boolean,
    val scheduledTaskChargingEnabled: Boolean,
    val reservationExpirySeconds: Long,
    val lowBalanceCredits: String,
) {

    companion object {

        fun from(policy: AiCreditPolicy): AiCreditPolicyView = AiCreditPolicyView(
            accountingMode = policy.accountingMode.name,
            purchaseEnabled = policy.purchaseEnabled,
            refundEnabled = policy.refundEnabled,
            manualGrantEnabled = policy.manualGrantEnabled,
            scheduledTaskChargingEnabled = policy.scheduledTaskChargingEnabled,
            reservationExpirySeconds = policy.reservationExpirySeconds,
            lowBalanceCredits = AiCreditAmount.format(policy.lowBalanceThresholdMicros),
        )
    }
}
