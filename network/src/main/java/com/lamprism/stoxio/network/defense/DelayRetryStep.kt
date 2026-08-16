package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration
import java.util.concurrent.ThreadLocalRandom
import org.springframework.stereotype.Component

/**
 * Runs one bounded same-channel retry after warmup or a short Retry-After delay.
 *
 * Long Retry-After values stay as a terminal RATE_LIMITED outcome for the next request gate; the
 * chain never sleeps past the sync recovery bound.
 *
 * @author RollW
 */
@Component
class DelayRetryStep : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        if (context.request == null || context.retryAttempted) {
            return DefenseStepResult.CONTINUE
        }
        val failureKind = context.failureKind ?: return DefenseStepResult.CONTINUE
        if (failureKind !in RETRYABLE_FAILURE_KINDS) {
            return DefenseStepResult.CONTINUE
        }
        val retryAfter = context.retryAfter
        if (retryAfter != null && retryAfter > MAX_SYNC_RETRY_AFTER) {
            return DefenseStepResult.CONTINUE
        }
        if (retryAfter == null && !context.warmupSucceeded) {
            return DefenseStepResult.CONTINUE
        }
        sleepBeforeRetry(retryAfter)
        context.markRetryAttempted()
        val retryChannelId = context.failedChannelId ?: context.channelId
        context.rotateTo(retryChannelId)
        context.request?.sourceRequestContext?.bindChannel(retryChannelId)
        return DefenseStepResult.RETRY
    }

    override fun order(): Int = ORDER

    private fun sleepBeforeRetry(retryAfter: Duration?) {
        val delayMillis = retryAfter?.toMillis() ?: DEFAULT_RETRY_DELAY_MILLIS
        Thread.sleep(delayMillis + ThreadLocalRandom.current().nextLong(RETRY_JITTER_MILLIS + 1))
    }

    companion object {
        private const val ORDER = 75
        private const val DEFAULT_RETRY_DELAY_MILLIS = 1_000L
        private const val RETRY_JITTER_MILLIS = 500L
        private val MAX_SYNC_RETRY_AFTER = Duration.ofSeconds(2)
        private val RETRYABLE_FAILURE_KINDS = setOf(
            SourceFailureKind.TRANSIENT,
            SourceFailureKind.RATE_LIMITED,
            SourceFailureKind.ACCESS_DENIED,
            SourceFailureKind.CAPTCHA,
            SourceFailureKind.INVALID_RESPONSE,
        )
    }
}
