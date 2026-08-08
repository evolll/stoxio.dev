package com.lamprism.stoxio.market.facts.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.facts.DailyPurchaseLimitStatus
import com.lamprism.stoxio.market.facts.FundPurchaseAvailability
import com.lamprism.stoxio.market.facts.FundSubscriptionRuleSnapshotPayload
import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import com.lamprism.stoxio.market.facts.collector.InstrumentSnapshotCollector
import com.lamprism.stoxio.market.profile.BuyClosedStatus
import com.lamprism.stoxio.market.profile.BuyLargeLimitedStatus
import com.lamprism.stoxio.market.profile.BuyOpenStatus
import com.lamprism.stoxio.market.profile.BuyUnknownStatus
import com.lamprism.stoxio.market.profile.collector.fund.eastmoney.EastMoneyFundProfileClient
import com.lamprism.stoxio.market.profile.collector.fund.eastmoney.EastMoneyFundProfileParser
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Clock
import java.time.Instant
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Collects EastMoney-channel fund purchase rules into generic fact snapshots.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyFundSubscriptionRuleSnapshotCollector(
    private val client: EastMoneyFundProfileClient,
    private val clock: Clock,
) : InstrumentSnapshotCollector {

    private val parser = EastMoneyFundProfileParser()

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(instrumentId: InstrumentId, type: InstrumentSnapshotType): Boolean {
        return instrumentId.type == InstrumentType.FUND &&
                instrumentId.region == Region.CN &&
                type == InstrumentSnapshotType.FUND_SUBSCRIPTION_RULE
    }

    override fun collect(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        context: SourceRequestContext?,
    ): InstrumentSnapshot? {
        val profile = parser.parseTradeConstraints(client.getFeePage(instrumentId.code, context)) ?: return null
        val now = Instant.now(clock)
        val buyStatus = profile.constraints.buyStatus()
        val payload = when (buyStatus) {
            is BuyOpenStatus -> FundSubscriptionRuleSnapshotPayload(
                source = SOURCE_NAME,
                channel = CHANNEL,
                purchaseAvailability = FundPurchaseAvailability.OPEN,
                dailyPurchaseLimitStatus = DailyPurchaseLimitStatus.UNLIMITED,
            )

            is BuyLargeLimitedStatus -> FundSubscriptionRuleSnapshotPayload(
                source = SOURCE_NAME,
                channel = CHANNEL,
                purchaseAvailability = FundPurchaseAvailability.OPEN,
                dailyPurchaseLimit = buyStatus.maxBuyAmount,
                dailyPurchaseLimitStatus = DailyPurchaseLimitStatus.LIMITED,
            )

            is BuyClosedStatus -> FundSubscriptionRuleSnapshotPayload(
                source = SOURCE_NAME,
                channel = CHANNEL,
                purchaseAvailability = FundPurchaseAvailability.SUSPENDED,
                dailyPurchaseLimitStatus = DailyPurchaseLimitStatus.UNKNOWN,
            )

            is BuyUnknownStatus -> FundSubscriptionRuleSnapshotPayload(
                source = SOURCE_NAME,
                channel = CHANNEL,
                purchaseAvailability = FundPurchaseAvailability.UNKNOWN,
                dailyPurchaseLimitStatus = DailyPurchaseLimitStatus.UNKNOWN,
            )
        }
        return InstrumentSnapshot(
            instrumentId = instrumentId,
            type = type,
            observedAt = now,
            payload = payload,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
    }

    private companion object {
        private const val SOURCE_NAME = "eastmoney-fund-subscription-rule"
        private const val CHANNEL = "EASTMONEY"
    }
}
