package com.lamprism.stoxio.server.web.controller.credit.model

import com.lamprism.stoxio.agent.credit.AiCreditAmount

/**
 * HTTP request for an operator-authorized manual grant.
 *
 * @author RollW
 */
data class AiCreditGrantRequest(
    val amountCredits: String,
    val reason: String,
) {

    fun amountMicros(): Long = AiCreditAmount.parse(amountCredits).also {
        require(it > 0L) { "Granted AI credit must be positive." }
    }
}
