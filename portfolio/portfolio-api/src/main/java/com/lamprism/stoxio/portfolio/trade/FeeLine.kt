package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * One fee or tax line in a trade fee detail.
 *
 * @author RollW
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type", visible = true)
@JsonSubTypes(
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "COMMISSION"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "STAMP_DUTY"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "TRANSFER_FEE"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "PLATFORM_FEE"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "SUBSCRIPTION_FEE"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "REDEMPTION_FEE"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "MANAGEMENT_FEE"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "CUSTODY_FEE"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "SALES_SERVICE_FEE"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "TAX"),
    JsonSubTypes.Type(value = StandardFeeLine::class, name = "OTHER"),
)
interface FeeLine {
    val type: FeeType
    val amount: Money
}
