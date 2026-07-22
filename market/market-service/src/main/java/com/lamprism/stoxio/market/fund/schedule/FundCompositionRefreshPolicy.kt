package com.lamprism.stoxio.market.fund.schedule

import java.time.Clock
import java.time.Duration
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Limits refreshes of quarterly fund disclosures while allowing immediate first collection.
 *
 * @author RollW
 */
@Component
class FundCompositionRefreshPolicy(
    private val clock: Clock,
) {

    fun shouldRefresh(lastSuccessfulAt: Instant?): Boolean {
        if (lastSuccessfulAt == null) {
            return true
        }
        return !lastSuccessfulAt.plus(REFRESH_INTERVAL).isAfter(clock.instant())
    }

    private companion object {
        private val REFRESH_INTERVAL = Duration.ofDays(30)
    }
}
