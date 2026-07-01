package com.lamprism.stoxio.market.profile

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Typed payload stored in an instrument profile row.
 *
 * @author RollW
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.EXISTING_PROPERTY,
    property = "profileType",
    visible = true,
)
@JsonSubTypes(
    JsonSubTypes.Type(value = InstrumentTradeConstraintsProfile::class, name = "TRADE_CONSTRAINTS"),
    JsonSubTypes.Type(value = InstrumentFeeScheduleProfile::class, name = "FEE_SCHEDULE"),
    JsonSubTypes.Type(value = InstrumentContractSpecProfile::class, name = "CONTRACT_SPEC"),
)
interface InstrumentProfilePayload {
    val profileType: InstrumentProfileType
}
