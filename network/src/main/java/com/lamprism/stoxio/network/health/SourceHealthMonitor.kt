package com.lamprism.stoxio.network.health

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks source availability and controls recovery probes.
 *
 * @author RollW
 */
@Component
class SourceHealthMonitor(
    private val clock: Clock,
) {
    private val records = ConcurrentHashMap<SourceHealthKey, SourceHealthRecord>()

    fun tryAcquire(key: SourceHealthKey): SourceRequestPermit? {
        val now = clock.instant()
        val record = records.computeIfAbsent(key) { SourceHealthRecord() }
        return if (record.tryAcquire(now)) SourceRequestPermit(key) else null
    }

    fun recordSuccess(permit: SourceRequestPermit) {
        if (permit.completed.compareAndSet(false, true)) {
            records.computeIfAbsent(permit.key) { SourceHealthRecord() }.recordSuccess()
        }
    }

    fun recordFailure(
        permit: SourceRequestPermit,
        failureKind: SourceFailureKind,
        retryAfter: Duration? = null,
    ) {
        if (permit.completed.compareAndSet(false, true)) {
            val record = records.computeIfAbsent(permit.key) { SourceHealthRecord() }
            record.recordFailure(failureKind, retryAfter, clock.instant())
            logSuspension(permit.key, record.status())
        }
    }

    fun status(key: SourceHealthKey): SourceHealthStatus =
        records[key]?.status() ?: SourceHealthStatus(SourceHealthState.ACTIVE, 0, null, null)

    fun isAvailable(key: SourceHealthKey): Boolean =
        records.computeIfAbsent(key) { SourceHealthRecord() }.isAvailable(clock.instant())

    fun recordSuccess(key: SourceHealthKey) {
        records.computeIfAbsent(key) { SourceHealthRecord() }.recordSuccess()
    }

    fun recordFailure(key: SourceHealthKey, failureKind: SourceFailureKind = SourceFailureKind.TRANSIENT) {
        val record = records.computeIfAbsent(key) { SourceHealthRecord() }
        record.recordFailure(failureKind, null, clock.instant())
        logSuspension(key, record.status())
    }

    fun reset(key: SourceHealthKey) {
        records.remove(key)
    }

    // Compatibility methods for existing sources. New integrations should use request permits.
    fun isHealthy(sourceName: String): Boolean = isAvailable(legacyKey(sourceName))

    fun recordSuccess(sourceName: String) {
        recordSuccess(legacyKey(sourceName))
    }

    fun recordFailure(sourceName: String) {
        recordFailure(legacyKey(sourceName))
    }

    private fun legacyKey(sourceName: String): SourceHealthKey = SourceHealthKey("legacy", sourceName)

    private fun logSuspension(key: SourceHealthKey, status: SourceHealthStatus) {
        if (status.state == SourceHealthState.SUSPENDED || status.state == SourceHealthState.DISABLED) {
            logger.warn(
                "Source suspended: scope={}, name={}, kind={}, consecutiveFailures={}, suspendedUntil={}",
                key.scope,
                key.name,
                status.lastFailureKind,
                status.consecutiveFailures,
                status.suspendedUntil,
            )
        }
    }

    private class SourceHealthRecord {
        private var state = SourceHealthState.ACTIVE
        private var consecutiveFailures = 0
        private var lastFailureKind: SourceFailureKind? = null
        private var suspendedUntil: Instant? = null

        @Synchronized
        fun tryAcquire(now: Instant): Boolean = when (state) {
            SourceHealthState.ACTIVE -> true
            SourceHealthState.PROBING, SourceHealthState.DISABLED -> false
            SourceHealthState.SUSPENDED -> {
                if (suspendedUntil?.isAfter(now) == true) {
                    false
                } else {
                    state = SourceHealthState.PROBING
                    true
                }
            }
        }

        @Synchronized
        fun isAvailable(now: Instant): Boolean {
            if (state == SourceHealthState.ACTIVE) {
                return true
            }
            return state == SourceHealthState.SUSPENDED && suspendedUntil?.isAfter(now) == false
        }

        @Synchronized
        fun recordSuccess() {
            state = SourceHealthState.ACTIVE
            consecutiveFailures = 0
            lastFailureKind = null
            suspendedUntil = null
        }

        @Synchronized
        fun recordFailure(failureKind: SourceFailureKind, retryAfter: Duration?, now: Instant) {
            consecutiveFailures++
            lastFailureKind = failureKind

            val suspension = suspensionFor(failureKind, retryAfter)
            if (suspension == null) {
                state = SourceHealthState.ACTIVE
                return
            }

            state = if (failureKind == SourceFailureKind.AUTHENTICATION_ERROR) {
                SourceHealthState.DISABLED
            } else {
                SourceHealthState.SUSPENDED
            }
            suspendedUntil = suspension.let(now::plus)
        }

        @Synchronized
        fun status(): SourceHealthStatus = SourceHealthStatus(
            state,
            consecutiveFailures,
            lastFailureKind,
            suspendedUntil,
        )

        private fun suspensionFor(failureKind: SourceFailureKind, retryAfter: Duration?): Duration? = when (failureKind) {
            SourceFailureKind.AUTHENTICATION_ERROR -> Duration.ZERO
            SourceFailureKind.RATE_LIMITED -> retryAfter ?: RATE_LIMIT_COOLDOWN
            SourceFailureKind.ACCESS_DENIED, SourceFailureKind.CAPTCHA -> accessDeniedCooldown()
            SourceFailureKind.PARSER_ERROR, SourceFailureKind.INVALID_RESPONSE ->
                if (consecutiveFailures >= PARSER_FAILURE_THRESHOLD) PARSER_COOLDOWN else null
            SourceFailureKind.TRANSIENT ->
                if (consecutiveFailures >= TRANSIENT_FAILURE_THRESHOLD) TRANSIENT_COOLDOWN else null
        }

        private fun accessDeniedCooldown(): Duration {
            val multiplier = 1L shl (consecutiveFailures - 1).coerceAtMost(MAX_BACKOFF_SHIFT)
            return ACCESS_DENIED_COOLDOWN.multipliedBy(multiplier)
        }
    }

    private companion object {
        private val logger = LoggerFactory.getLogger(SourceHealthMonitor::class.java)
        private const val TRANSIENT_FAILURE_THRESHOLD = 3
        private const val PARSER_FAILURE_THRESHOLD = 2
        private const val MAX_BACKOFF_SHIFT = 2
        private val TRANSIENT_COOLDOWN = Duration.ofMinutes(5)
        private val RATE_LIMIT_COOLDOWN = Duration.ofMinutes(15)
        private val PARSER_COOLDOWN = Duration.ofMinutes(30)
        private val ACCESS_DENIED_COOLDOWN = Duration.ofHours(1)
    }
}
