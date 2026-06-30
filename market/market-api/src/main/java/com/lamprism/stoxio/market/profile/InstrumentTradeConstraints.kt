package com.lamprism.stoxio.market.profile

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Constraints that affect whether a trade can be entered or prefilled.
 *
 * @author RollW
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes(
    JsonSubTypes.Type(value = TradeOpenConstraints::class, name = "OPEN"),
    JsonSubTypes.Type(value = TradeLargeLimitedConstraints::class, name = "LARGE_LIMITED"),
    JsonSubTypes.Type(value = TradeBuyClosedConstraints::class, name = "BUY_CLOSED"),
    JsonSubTypes.Type(value = TradeClosedConstraints::class, name = "CLOSED"),
    JsonSubTypes.Type(value = TradeUnknownConstraints::class, name = "UNKNOWN"),
)
sealed interface InstrumentTradeConstraints {
    fun buyStatus(): BuyStatus
    fun sellStatus(): SellStatus
}
