package com.lamprism.stoxio.portfolio.event

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Payload for a user-specific portfolio event.
 *
 * @author RollW
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type", visible = true)
@JsonSubTypes(
    JsonSubTypes.Type(value = CashAdjustmentPayload::class, name = "CASH_ADJUSTMENT"),
    JsonSubTypes.Type(value = QuantityAdjustmentPayload::class, name = "QUANTITY_ADJUSTMENT"),
    JsonSubTypes.Type(value = CorrectionPayload::class, name = "CORRECTION"),
)
interface PortfolioEventPayload {
    val type: PortfolioEventType
}
