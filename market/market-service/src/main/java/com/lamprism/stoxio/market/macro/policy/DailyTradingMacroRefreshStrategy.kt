package com.lamprism.stoxio.market.macro.policy

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.springframework.stereotype.Component

/**
 * Refreshes market-derived macro series once per weekday.
 *
 * @author RollW
 */
@Component
class DailyTradingMacroRefreshStrategy : MacroRefreshStrategy {

    override fun shouldRefresh(lastSuccessfulAt: Instant?, now: Instant): Boolean {
        if (lastSuccessfulAt == null) {
            return true
        }
        if (now.atZone(MARKET_ZONE).dayOfWeek in WEEKEND) {
            return false
        }
        return !lastSuccessfulAt.plus(MINIMUM_INTERVAL).isAfter(now)
    }

    private companion object {
        private val MARKET_ZONE = ZoneId.of("Asia/Shanghai")
        private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        private val MINIMUM_INTERVAL = Duration.ofHours(20)
    }
}
