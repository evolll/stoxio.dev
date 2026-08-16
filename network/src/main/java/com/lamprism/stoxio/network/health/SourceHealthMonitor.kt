package com.lamprism.stoxio.network.health

import com.lamprism.stoxio.runtime.RuntimeStateKey
import com.lamprism.stoxio.runtime.RuntimeStateStore
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Tracks source availability and controls recovery probes.
 *
 * @author RollW
 */
@Component
class SourceHealthMonitor(
    private val clock: Clock,
    private val runtimeStateStore: RuntimeStateStore,
    private val failureListeners: List<SourceFailureListener> = emptyList(),
) {
    private val records = ConcurrentHashMap<SourceHealthKey, SourceHealthRecord>()

    fun tryAcquire(key: SourceHealthKey): SourceRequestPermit? = tryAcquire(key, null)

    fun tryAcquire(key: SourceHealthKey, context: SourceRequestContext?): SourceRequestPermit? {
        val now = clock.instant()
        val record = record(key)
        return if (record.tryAcquire(now)) SourceRequestPermit(key, context) else null
    }

    fun recordSuccess(permit: SourceRequestPermit) {
        if (permit.completed.compareAndSet(false, true)) {
            if (permit.requestContext?.transportOutcome == SourceRequestContext.TransportOutcome.FAILURE) {
                return
            }
            val effectiveKey = permit.effectiveKey()
            if (effectiveKey != permit.key) {
                // A proxy probe may have fallen back to direct access. Close the original probe so
                // that one fallback cannot leave the proxy permanently stuck in PROBING.
                recordFailure(permit.key, SourceFailureKind.TRANSIENT)
            }
            recordSuccess(effectiveKey)
        }
    }

    fun recordFailure(
        permit: SourceRequestPermit,
        failureKind: SourceFailureKind,
        retryAfter: Duration? = null,
    ) {
        if (permit.completed.compareAndSet(false, true)) {
            if (permit.requestContext?.transportOutcome == SourceRequestContext.TransportOutcome.FAILURE) {
                return
            }
            val effectiveKey = permit.effectiveKey()
            if (effectiveKey != permit.key) {
                recordFailure(permit.key, failureKind, retryAfter)
            }
            recordFailure(effectiveKey, failureKind, retryAfter)
        }
    }

    /**
     * Records a transport success for the channel-bound context without completing its permit.
     */
    fun recordTransportSuccess(context: SourceRequestContext) {
        context.markTransportSuccess()
        val effectiveKey = context.effectiveKey()
        if (effectiveKey != context.healthKey()) {
            recordFailure(context.healthKey(), SourceFailureKind.TRANSIENT)
        }
        recordSuccess(effectiveKey)
    }

    /**
     * Records a transport failure for the channel-bound context without completing its permit.
     */
    fun recordTransportFailure(
        context: SourceRequestContext,
        failureKind: SourceFailureKind,
        retryAfter: Duration?,
    ) {
        context.markTransportFailure(failureKind, retryAfter)
        val effectiveKey = context.effectiveKey()
        if (effectiveKey != context.healthKey()) {
            recordFailure(context.healthKey(), failureKind, retryAfter)
        }
        recordFailure(effectiveKey, failureKind, retryAfter)
    }

    fun status(key: SourceHealthKey): SourceHealthStatus =
        record(key).status()

    fun isAvailable(key: SourceHealthKey): Boolean =
        record(key).isAvailable(clock.instant())

    fun recordSuccess(key: SourceHealthKey) {
        val record = record(key)
        synchronized(record) {
            if (record.recordSuccess()) {
                removeSnapshot(key)
            }
        }
    }

    fun recordFailure(key: SourceHealthKey, failureKind: SourceFailureKind = SourceFailureKind.TRANSIENT) {
        recordFailure(key, failureKind, null)
    }

    fun reset(key: SourceHealthKey) {
        records.remove(key)
        removeSnapshot(key)
    }

    fun listAll(): List<SourceHealthEntry> =
        records.entries.map { (key, record) -> SourceHealthEntry(key, record.status()) }

    fun status(scope: String, name: String, channelId: String?): SourceHealthStatus =
        status(SourceHealthKey(scope, name, channelId))

    fun reset(scope: String, name: String, channelId: String?) {
        reset(SourceHealthKey(scope, name, channelId))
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

    private fun record(key: SourceHealthKey): SourceHealthRecord =
        records.computeIfAbsent(key) { sourceKey ->
            SourceHealthRecord(readSnapshot(sourceKey))
        }

    fun recordFailure(
        key: SourceHealthKey,
        failureKind: SourceFailureKind,
        retryAfter: Duration?,
    ) {
        val record = record(key)
        val status = synchronized(record) {
            record.recordFailure(failureKind, retryAfter, clock.instant()).also { updated ->
                writeSnapshot(key, updated)
            }
        }
        logSuspension(key, status)
        notifySuspended(key, status)
    }

    private fun notifySuspended(key: SourceHealthKey, status: SourceHealthStatus) {
        if (status.state != SourceHealthState.SUSPENDED) {
            return
        }
        for (listener in failureListeners) {
            runCatching {
                listener.onSuspended(key, status)
            }.onFailure { cause ->
                logger.warn(
                    "Source failure listener failed: scope={}, name={}, channel={}",
                    key.scope,
                    key.name,
                    key.channelId,
                    cause,
                )
            }
        }
    }

    private fun readSnapshot(key: SourceHealthKey): SourceHealthSnapshot? = runCatching {
        runtimeStateStore.get(runtimeKey(key))
    }.getOrElse { cause ->
        logger.warn(
            "Failed to restore source health state: scope={}, name={}, channel={}",
            key.scope,
            key.name,
            key.channelId,
            cause,
        )
        removeSnapshot(key)
        null
    }

    private fun writeSnapshot(key: SourceHealthKey, status: SourceHealthStatus) {
        if (status.state == SourceHealthState.PROBING) {
            return
        }
        runCatching {
            runtimeStateStore.update(runtimeKey(key)) {
                SourceHealthSnapshot(
                    state = status.state,
                    consecutiveFailures = status.consecutiveFailures,
                    lastFailureKind = status.lastFailureKind,
                    suspendedUntil = status.suspendedUntil,
                )
            }
        }.onFailure { cause ->
            logger.warn(
                "Failed to persist source health state: scope={}, name={}, channel={}",
                key.scope,
                key.name,
                key.channelId,
                cause,
            )
        }
    }

    private fun removeSnapshot(key: SourceHealthKey) {
        runCatching {
            runtimeStateStore.remove(runtimeKey(key))
        }.onFailure { cause ->
            logger.warn(
                "Failed to remove source health state: scope={}, name={}, channel={}",
                key.scope,
                key.name,
                key.channelId,
                cause,
            )
        }
    }

    private fun runtimeKey(key: SourceHealthKey): RuntimeStateKey<SourceHealthSnapshot> {
        // Keep the old identity for source-only keys so existing non-market health records remain
        // readable. Channel-bound keys get an additional component and therefore cannot collide.
        val identity = if (key.channelId == null) {
            "${key.scope}\u0000${key.name}"
        } else {
            "${key.scope}\u0000${key.name}\u0000${key.channelId}"
        }.toByteArray(StandardCharsets.UTF_8)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(identity)
        return RuntimeStateKey("network.source-health.$encoded", SourceHealthSnapshot::class.java)
    }

    private fun logSuspension(key: SourceHealthKey, status: SourceHealthStatus) {
        if (status.state == SourceHealthState.SUSPENDED || status.state == SourceHealthState.DISABLED) {
            logger.warn(
                "Source suspended: scope={}, name={}, channel={}, kind={}, consecutiveFailures={}, suspendedUntil={}",
                key.scope,
                key.name,
                key.channelId,
                status.lastFailureKind,
                status.consecutiveFailures,
                status.suspendedUntil,
            )
        }
    }

    private class SourceHealthRecord(snapshot: SourceHealthSnapshot?) {
        private var state = stableState(snapshot)
        private var consecutiveFailures = snapshot?.consecutiveFailures ?: 0
        private var lastFailureKind: SourceFailureKind? = snapshot?.lastFailureKind
        private var suspendedUntil: Instant? = stableSuspension(snapshot)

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
        fun recordSuccess(): Boolean {
            val changed = state != SourceHealthState.ACTIVE ||
                    consecutiveFailures != 0 ||
                    lastFailureKind != null ||
                    suspendedUntil != null
            state = SourceHealthState.ACTIVE
            consecutiveFailures = 0
            lastFailureKind = null
            suspendedUntil = null
            return changed
        }

        @Synchronized
        fun recordFailure(
            failureKind: SourceFailureKind,
            retryAfter: Duration?,
            now: Instant,
        ): SourceHealthStatus {
            consecutiveFailures++
            lastFailureKind = failureKind

            val suspension = suspensionFor(failureKind, retryAfter)
            if (suspension == null) {
                state = SourceHealthState.ACTIVE
                return status()
            }

            state = if (failureKind == SourceFailureKind.AUTHENTICATION_ERROR) {
                SourceHealthState.DISABLED
            } else {
                SourceHealthState.SUSPENDED
            }
            suspendedUntil = suspension.let(now::plus)
            return status()
        }

        @Synchronized
        fun status(): SourceHealthStatus = SourceHealthStatus(
            state,
            consecutiveFailures,
            lastFailureKind,
            suspendedUntil,
        )

        private fun suspensionFor(failureKind: SourceFailureKind, retryAfter: Duration?): Duration? =
            when (failureKind) {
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

        companion object {
            private fun stableState(snapshot: SourceHealthSnapshot?): SourceHealthState = when (snapshot?.state) {
                null -> SourceHealthState.ACTIVE
                SourceHealthState.PROBING -> SourceHealthState.SUSPENDED
                else -> snapshot.state
            }

            private fun stableSuspension(snapshot: SourceHealthSnapshot?): Instant? =
                if (snapshot?.state == SourceHealthState.PROBING) {
                    Instant.EPOCH
                } else {
                    snapshot?.suspendedUntil
                }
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
