package com.lamprism.stoxio.market.facts

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Typed JSON payload stored by an instrument snapshot.
 *
 * @author RollW
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.EXISTING_PROPERTY,
    property = "snapshotType",
    visible = true,
)
@JsonSubTypes(
    JsonSubTypes.Type(value = ValuationSnapshotPayload::class, name = "VALUATION"),
    JsonSubTypes.Type(value = FinancialReportSnapshotPayload::class, name = "FINANCIAL_REPORT"),
    JsonSubTypes.Type(value = FundSubscriptionRuleSnapshotPayload::class, name = "FUND_SUBSCRIPTION_RULE"),
)
interface InstrumentSnapshotPayload {
    val snapshotType: InstrumentSnapshotType
    val source: String
    val sourceRevision: String?
}
