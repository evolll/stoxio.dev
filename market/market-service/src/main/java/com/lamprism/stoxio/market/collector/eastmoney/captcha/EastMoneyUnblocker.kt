package com.lamprism.stoxio.market.collector.eastmoney.captcha

import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component

/**
 * Attempts to clear an EastMoney IP block in the background by solving the slider captcha, then
 * restoring the source's health so the primary source resumes.
 *
 * This is a best-effort, fire-and-forget recovery path triggered when EastMoney requests start
 * failing. It must never affect the calling market request: it runs on a shared executor, swallows
 * all errors, and only flips health back to healthy on a confirmed captcha pass. Because each captcha
 * context allows a single submission and EastMoney returns "too many tries" when hammered, the
 * trigger is guarded so at most one attempt runs at a time and attempts are spaced by a cooldown.
 *
 * Source fallback itself is handled elsewhere (via [SourceHealthMonitor]); this only tries to bring
 * EastMoney back, it is not on the quote/candle hot path. The work is submitted to an injected
 * [Executor] rather than via `@Async` so the same-bean trigger cannot accidentally run inline (a
 * self-invoked `@Async` method bypasses the Spring proxy and would block the caller).
 *
 * @author RollW
 */
@Component
class EastMoneyUnblocker(
    private val solver: EastMoneyCaptchaSolver,
    private val healthMonitor: SourceHealthMonitor,
    @param:Qualifier("mainScheduledExecutorService") private val executor: Executor,
) {

    private val states = ConcurrentHashMap<String, ChannelAttemptState>()

    /**
     * Requests a background unblock attempt for [sourceName]. Returns immediately. The attempt is
     * skipped if one is already running or if another ran within the cooldown. Safe to call on every
     * failure.
     *
     * @param sourceName the health-monitor key for EastMoney
     * @param channelId the outbound channel whose exit IP and cookies must be reused
     */
    fun requestUnblock(sourceName: String, channelId: String) {
        val state = stateOf(sourceName, channelId)
        val now = System.currentTimeMillis()
        val previous = state.lastAttemptAt.get()
        val sinceLast = now - previous
        if (sinceLast < ATTEMPT_COOLDOWN_MS) {
            logger.debug(
                "Unblock request for [{}:{}] skipped: within cooldown ({}s of {}s elapsed)",
                sourceName,
                channelId,
                sinceLast / 1000,
                ATTEMPT_COOLDOWN_MS / 1000,
            )
            return
        }
        if (!state.running.compareAndSet(false, true)) {
            logger.debug("Unblock request for [{}:{}] skipped: an attempt is already running", sourceName, channelId)
            return
        }
        if (!state.lastAttemptAt.compareAndSet(previous, now)) {
            state.running.set(false)
            logger.debug("Unblock request for [{}:{}] skipped: lost the race to another trigger", sourceName, channelId)
            return
        }
        logger.info("Dispatching background captcha unblock attempt for [{}:{}]", sourceName, channelId)
        executor.execute { runUnblock(sourceName, channelId, state) }
    }

    /**
     * Runs the unblock attempt. Errors are contained; the running guard is always released. Intended
     * to be invoked on the executor by [requestUnblock], not called directly.
     */
    private fun runUnblock(sourceName: String, channelId: String, state: ChannelAttemptState) {
        val startedAt = System.currentTimeMillis()
        try {
            if (!solver.isBlocked(channelId)) {
                logger.info("Unblock for [{}:{}] aborted: checkuser reports not blocked", sourceName, channelId)
                return
            }
            logger.info("EastMoney [{}:{}] confirmed blocked; running captcha solve", sourceName, channelId)
            val passed = runCatching { solver.solve(channelId) }
                .onFailure { error ->
                    logger.warn(
                        "EastMoney captcha unblock errored for [{}:{}]",
                        sourceName,
                        channelId,
                        error
                    )
                }
                .getOrDefault(false)
            val elapsed = System.currentTimeMillis() - startedAt
            if (passed) {
                healthMonitor.recordSuccess(sourceName)
                logger.info(
                    "EastMoney [{}:{}] captcha PASSED in {}ms; source health restored",
                    sourceName,
                    channelId,
                    elapsed
                )
            } else {
                logger.info(
                    "EastMoney [{}:{}] captcha not passed this round ({}ms); leaving fallback in place",
                    sourceName,
                    channelId,
                    elapsed,
                )
            }
        } finally {
            state.running.set(false)
        }
    }

    private fun stateOf(sourceName: String, channelId: String): ChannelAttemptState {
        return states.computeIfAbsent("$sourceName:$channelId") { ChannelAttemptState() }
    }

    private class ChannelAttemptState {
        val running = AtomicBoolean(false)
        val lastAttemptAt = AtomicLong(0)
    }

    companion object {
        private val logger = LoggerFactory.getLogger(EastMoneyUnblocker::class.java)

        /**
         * Minimum spacing between unblock attempts. Captcha contexts are single-use and EastMoney
         * rejects rapid retries with "too many tries", and accumulating failures degrades the IP's
         * standing, so attempts are deliberately infrequent. Failed-attempt back-pressure matters more
         * than fast recovery here, since the source already falls back to Tencent/Sina meanwhile.
         */
        private const val ATTEMPT_COOLDOWN_MS = 10 * 60 * 1000L
    }
}
