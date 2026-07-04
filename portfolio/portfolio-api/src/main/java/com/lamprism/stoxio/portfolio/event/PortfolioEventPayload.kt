package com.lamprism.stoxio.portfolio.event

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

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

    @JsonIgnore
    fun isValid(): Boolean = false

    fun cashAdjustments(): List<Money> = emptyList()

    fun quantityChange(): BigDecimal = BigDecimal.ZERO
}
