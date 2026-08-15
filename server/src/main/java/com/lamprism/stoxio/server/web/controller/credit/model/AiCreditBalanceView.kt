package com.lamprism.stoxio.server.web.controller.credit.model

import com.lamprism.stoxio.agent.credit.AiCreditAmount
import com.lamprism.stoxio.agent.credit.AiCreditBalance

/**
 * Exact user credit balances represented as fixed-scale text.
 *
 * @author RollW
 */
data class AiCreditBalanceView(
    val availableCredits: String,
    val reservedCredits: String,
    val refundableCredits: String,
) {

    companion object {

        fun from(balance: AiCreditBalance): AiCreditBalanceView = AiCreditBalanceView(
            availableCredits = AiCreditAmount.format(balance.availableMicros),
            reservedCredits = AiCreditAmount.format(balance.reservedMicros),
            refundableCredits = AiCreditAmount.format(balance.refundableMicros),
        )
    }
}
