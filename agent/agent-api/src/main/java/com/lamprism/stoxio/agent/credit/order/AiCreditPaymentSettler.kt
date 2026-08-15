package com.lamprism.stoxio.agent.credit.order

import com.lamprism.stoxio.common.Money

/**
 * Applies a payment that has already been verified by a trusted payment adapter.
 *
 * This role deliberately has no public HTTP endpoint. Payment signature verification and provider
 * reconciliation belong to the adapter that invokes it.
 *
 * @author RollW
 */
interface AiCreditPaymentSettler {

    fun settleVerifiedPayment(
        orderResourceId: String,
        paymentReference: String,
        paidAmount: Money,
    ): AiCreditOrder
}
