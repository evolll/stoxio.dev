package com.lamprism.stoxio.server.web.controller.credit.model

import com.lamprism.stoxio.agent.credit.AiCreditAmount
import com.lamprism.stoxio.agent.credit.strategy.AiCreditOffer
import java.math.RoundingMode

/**
 * Published offer representation with exact textual amounts.
 *
 * @author RollW
 */
data class AiCreditOfferView(
    val resourceId: String,
    val type: String,
    val displayOrder: Int,
    val priceAmount: String,
    val priceCurrency: String,
    val baseCredits: String,
    val validityDays: Int?,
    val maximumPurchasesPerUser: Int?,
) {

    companion object {

        fun from(offer: AiCreditOffer): AiCreditOfferView = AiCreditOfferView(
            resourceId = offer.resourceId,
            type = offer.type.name,
            displayOrder = offer.displayOrder,
            priceAmount = offer.price.amount.setScale(6, RoundingMode.UNNECESSARY).toPlainString(),
            priceCurrency = offer.price.currency,
            baseCredits = AiCreditAmount.format(offer.baseCreditsMicros),
            validityDays = offer.validityDays,
            maximumPurchasesPerUser = offer.maximumPurchasesPerUser,
        )
    }
}
