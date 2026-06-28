package com.lamprism.stoxio.portfolio.event

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Payload for a market-level instrument event.
 *
 * @author RollW
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type", visible = true)
@JsonSubTypes(
    JsonSubTypes.Type(value = CashDividendPayload::class, name = "CASH_DIVIDEND"),
    JsonSubTypes.Type(value = SplitPayload::class, name = "SPLIT"),
    JsonSubTypes.Type(value = SplitPayload::class, name = "REVERSE_SPLIT"),
    JsonSubTypes.Type(value = InstrumentCorrectionPayload::class, name = "CORRECTION"),
)
interface InstrumentEventPayload {
    val type: InstrumentEventType
}
