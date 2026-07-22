package com.lamprism.stoxio.market.news.query

import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * Lightweight refresh policy for on-demand news collection.
 *
 * @author RollW
 */
@Component
class NewsRefreshPolicyImpl : NewsRefreshPolicy {

    private val attempts = ConcurrentHashMap<String, RefreshAttempt>()

    override fun shouldRefresh(target: NewsRefreshTarget, latestStoredAt: Instant?): Boolean {
        val now = Instant.now()
        if (latestStoredAt == null) {
            return true
        }
        if (latestStoredAt.isAfter(now.minus(MAX_STORED_NEWS_AGE))) {
            return false
        }
        val attempt = attempts[keyOf(target)] ?: return true
        return attempt.nextAllowedAt().isBefore(now)
    }

    override fun recordRefresh(target: NewsRefreshTarget, collectedItemCount: Int) {
        attempts[keyOf(target)] = RefreshAttempt(Instant.now(), collectedItemCount)
    }

    private fun keyOf(target: NewsRefreshTarget): String {
        return when (target) {
            is NewsRefreshTarget.Instrument -> "$INSTRUMENT_SCOPE:${target.instrumentId.trim()}"
            is NewsRefreshTarget.Category -> "$CATEGORY_SCOPE:${target.category.name}"
        }
    }

    private data class RefreshAttempt(
        val attemptedAt: Instant,
        val collectedItemCount: Int,
    ) {

        fun nextAllowedAt(): Instant {
            val interval = if (collectedItemCount > 0) {
                USEFUL_REFRESH_INTERVAL
            } else {
                EMPTY_REFRESH_RETRY_INTERVAL
            }
            return attemptedAt.plus(interval)
        }
    }

    companion object {
        private const val INSTRUMENT_SCOPE = "instrument"
        private const val CATEGORY_SCOPE = "category"
        private val MAX_STORED_NEWS_AGE: Duration = Duration.ofMinutes(20)
        private val USEFUL_REFRESH_INTERVAL: Duration = Duration.ofMinutes(15)
        private val EMPTY_REFRESH_RETRY_INTERVAL: Duration = Duration.ofMinutes(3)
    }
}
