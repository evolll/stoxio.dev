package com.lamprism.stoxio.agent.credit.order

/**
 * Applies a refund already confirmed by a trusted payment adapter.
 *
 * Only unused, refundable credit from a paid order can be removed. Manual grants and promotional
 * bonus credit are never refundable through this role.
 *
 * @author RollW
 */
interface AiCreditRefundSettler {

    fun settleVerifiedRefund(
        orderResourceId: String,
        refundReference: String,
        refundedMicros: Long,
    ): AiCreditOrder
}
