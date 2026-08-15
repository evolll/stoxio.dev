package com.lamprism.stoxio.agent.credit.strategy

import com.lamprism.stoxio.common.Money

/**
 * A published commercial offer. Paid base credits are refundable; promotion bonuses are not.
 *
 * @author RollW
 */
data class AiCreditOffer(
    val resourceId: String,
    val type: AiCreditOfferType,
    val enabled: Boolean,
    val displayOrder: Int,
    val price: Money,
    val baseCreditsMicros: Long,
    val validityDays: Int? = null,
    val maximumPurchasesPerUser: Int? = null,
)
