package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.common.Money

/**
 * Fund subscription rule observed from a named sales channel.
 *
 * @author RollW
 */
data class FundSubscriptionRuleSnapshotPayload(
    override val source: String,
    val channel: String,
    val purchaseAvailability: FundPurchaseAvailability,
    val dailyPurchaseLimit: Money? = null,
    val dailyPurchaseLimitStatus: DailyPurchaseLimitStatus,
    override val sourceRevision: String? = null,
    override val snapshotType: InstrumentSnapshotType = InstrumentSnapshotType.FUND_SUBSCRIPTION_RULE,
) : InstrumentSnapshotPayload
