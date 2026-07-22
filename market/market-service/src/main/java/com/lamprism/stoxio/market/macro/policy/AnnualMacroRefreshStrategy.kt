package com.lamprism.stoxio.market.macro.policy

import java.time.Duration
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Refreshes annual series at a low cadence while always collecting missing data.
 *
 * @author RollW
 */
@Component
class AnnualMacroRefreshStrategy : MacroRefreshStrategy {

    override fun shouldRefresh(lastSuccessfulAt: Instant?, now: Instant): Boolean =
        lastSuccessfulAt == null || !lastSuccessfulAt.plus(INTERVAL).isAfter(now)

    private companion object {
        private val INTERVAL = Duration.ofDays(120)
    }
}
