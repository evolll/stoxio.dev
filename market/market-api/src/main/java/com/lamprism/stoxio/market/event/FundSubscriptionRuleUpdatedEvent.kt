package com.lamprism.stoxio.market.event

import com.lamprism.stoxio.market.facts.FundSubscriptionRuleSnapshotPayload
import java.time.Instant

/**
 * Published after a fund subscription rule changes in normalized storage.
 *
 * @author RollW
 */
data class FundSubscriptionRuleUpdatedEvent(
    val instrumentId: String,
    val previous: FundSubscriptionRuleSnapshotPayload?,
    val current: FundSubscriptionRuleSnapshotPayload,
    val observedAt: Instant,
)
