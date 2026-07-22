package com.lamprism.stoxio.market.facts.collector

import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import java.time.Clock
import java.time.Duration
import org.springframework.stereotype.Component

/**
 * Limits periodic snapshot collection while allowing immediate first collection.
 *
 * @author RollW
 */
@Component
class InstrumentSnapshotRefreshPolicy(
    private val clock: Clock,
) {

    fun shouldRefresh(latest: InstrumentSnapshot?, interval: Duration): Boolean {
        if (latest == null) {
            return true
        }
        return !latest.updatedAt.plus(interval).isAfter(clock.instant())
    }
}
