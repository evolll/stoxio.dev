package com.lamprism.stoxio.market.macro.policy

import java.time.Duration
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Refreshes weekly publication series no more than once every seven days.
 *
 * @author RollW
 */
@Component
class WeeklyMacroRefreshStrategy : MacroRefreshStrategy {

    override fun shouldRefresh(lastSuccessfulAt: Instant?, now: Instant): Boolean =
        lastSuccessfulAt == null || !lastSuccessfulAt.plus(INTERVAL).isAfter(now)

    private companion object {
        private val INTERVAL = Duration.ofDays(7)
    }
}
