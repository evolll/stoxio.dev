package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.common.Money
import java.time.Instant

/**
 * One channel-specific fund subscription rule.
 *
 * @author RollW
 */
data class FundSubscriptionRuleFact(
    override val asOf: Instant,
    override val source: String,
    val channel: String,
    val purchaseAvailability: FundPurchaseAvailability,
    val dailyPurchaseLimit: Money?,
    val dailyPurchaseLimitStatus: DailyPurchaseLimitStatus,
    override val status: InstrumentFactStatus = InstrumentFactStatus.AVAILABLE,
    override val warning: String? = null,
    override val type: InstrumentSnapshotType = InstrumentSnapshotType.FUND_SUBSCRIPTION_RULE,
) : InstrumentFact
