package com.lamprism.stoxio.market.profile

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Current buy-side availability.
 *
 * @author RollW
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes(
    JsonSubTypes.Type(value = BuyOpenStatus::class, name = "OPEN"),
    JsonSubTypes.Type(value = BuyLargeLimitedStatus::class, name = "LARGE_LIMITED"),
    JsonSubTypes.Type(value = BuyClosedStatus::class, name = "CLOSED"),
    JsonSubTypes.Type(value = BuyUnknownStatus::class, name = "UNKNOWN"),
)
sealed interface BuyStatus
