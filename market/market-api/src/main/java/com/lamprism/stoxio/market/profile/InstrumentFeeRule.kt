package com.lamprism.stoxio.market.profile

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * One ordered fee rule in a schedule.
 *
 * @author RollW
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes(
    JsonSubTypes.Type(value = ByAmountFeeRule::class, name = "BY_AMOUNT"),
    JsonSubTypes.Type(value = ByHoldingDaysFeeRule::class, name = "BY_HOLDING_DAYS"),
    JsonSubTypes.Type(value = FixedFeeRule::class, name = "FIXED"),
    JsonSubTypes.Type(value = AnnualRateFeeRule::class, name = "ANNUAL_RATE"),
)
sealed interface InstrumentFeeRule {
    val type: InstrumentFeeType
}
