package com.lamprism.stoxio.agent.credit

/**
 * Lifecycle states for an AI credit order.
 *
 * @author RollW
 */
enum class AiCreditOrderStatus {
    PENDING_PAYMENT,
    PAID,
    PARTIALLY_REFUNDED,
    REFUNDED,
    CANCELLED,
}
