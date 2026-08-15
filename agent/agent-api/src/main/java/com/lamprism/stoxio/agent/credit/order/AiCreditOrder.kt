package com.lamprism.stoxio.agent.credit.order

import com.lamprism.stoxio.agent.credit.strategy.AiCreditOfferType
import com.lamprism.stoxio.common.Money
import java.time.Instant

/**
 * Immutable view of a commercial credit order and its payment lifecycle.
 *
 * @author RollW
 */
data class AiCreditOrder(
    val resourceId: String,
    val userId: Long,
    val offerResourceId: String,
    val offerType: AiCreditOfferType,
    val price: Money,
    val grantedMicros: Long,
    val refundableMicros: Long,
    val refundedMicros: Long,
    val status: AiCreditOrderStatus,
    val paymentReference: String?,
    val createdAt: Instant,
    val paidAt: Instant?,
    val updatedAt: Instant,
)
