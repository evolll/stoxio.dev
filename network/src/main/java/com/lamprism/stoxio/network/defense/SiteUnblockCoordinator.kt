package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceFailureListener
import com.lamprism.stoxio.network.health.SourceHealthKey
import com.lamprism.stoxio.network.health.SourceHealthMonitor
import com.lamprism.stoxio.network.health.SourceHealthStatus
import java.time.Clock
import java.time.Duration
import java.util.concurrent.Executor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component

/**
 * Background recovery coordinator driven by source suspension events.
 *
 * The failed channel id is captured from the health key and every recovery request is pinned to that
 * channel, so an unblock attempt never crosses proxies. The monitor is resolved lazily to break the
 * listener cycle created by the monitor collecting all [SourceFailureListener] beans.
 *
 * @author RollW
 */
@Component
class SiteUnblockCoordinator(
    private val siteDefenseRegistry: SiteDefenseRegistry,
    private val healthMonitorProvider: ObjectProvider<SourceHealthMonitor>,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
    clock: Clock,
) : SourceFailureListener {

    private val attemptGuard = ChannelAttemptGuard(clock, DEFAULT_COOLDOWN_MILLIS)

    fun requestUnblock(scope: String, sourceName: String, channelId: String): Boolean {
        val defenses = siteDefenseRegistry.matchingSource(sourceName)
        if (defenses.isEmpty()) {
            return false
        }
        val healthKey = SourceHealthKey(scope, sourceName, channelId)
        val guardKey = guardKeyOf(healthKey)
        val cooldownMillis = defenses.maxOfOrNull { defense -> defense.cooldownMillis() }
            ?: SiteDefense.DEFAULT_COOLDOWN_MILLIS
        if (!attemptGuard.tryStart(guardKey, cooldownMillis)) {
            return false
        }
        executor.execute {
            runUnblock(sourceName, channelId, defenses, guardKey, healthKey)
        }
        return true
    }

    override fun onSuspended(key: SourceHealthKey, status: SourceHealthStatus) {
        val failureKind = status.lastFailureKind ?: return
        if (failureKind !in TRIGGER_KINDS) {
            return
        }
        val channelId = key.channelId ?: return
        val defenses = siteDefenseRegistry.matchingSource(key.name)
        if (defenses.isEmpty()) {
            return
        }
        val guardKey = guardKeyOf(key)
        val cooldownMillis = defenses.maxOfOrNull { defense -> defense.cooldownMillis() }
            ?: SiteDefense.DEFAULT_COOLDOWN_MILLIS
        if (!attemptGuard.tryStart(guardKey, cooldownMillis)) {
            return
        }
        executor.execute {
            runUnblock(key.name, channelId, defenses, guardKey, key)
        }
    }

    private fun runUnblock(
        sourceName: String,
        channelId: String,
        defenses: List<SiteDefense>,
        guardKey: String,
        healthKey: SourceHealthKey?,
    ) {
        try {
            for (defense in defenses) {
                val result = runCatching {
                    defense.unblock(channelId, sourceName)
                }.onFailure { cause ->
                    logger.warn(
                        "Site unblock failed: source={}, channel={}, defense={}, reason={}",
                        sourceName,
                        channelId,
                        defense.javaClass.simpleName,
                        cause.message ?: cause.javaClass.simpleName,
                    )
                }.getOrDefault(SiteDefenseUnblockResult.FAILED)
                if (result == SiteDefenseUnblockResult.PASSED ||
                    result == SiteDefenseUnblockResult.NOT_BLOCKED
                ) {
                    if (healthKey != null) {
                        healthMonitorProvider.getObject().recordSuccess(healthKey)
                    }
                    return
                }
            }
        } finally {
            attemptGuard.finish(guardKey)
        }
    }

    private fun guardKeyOf(key: SourceHealthKey): String =
        "${key.scope}:${key.name}:${key.channelId}"

    companion object {
        private val logger = LoggerFactory.getLogger(SiteUnblockCoordinator::class.java)

        private val TRIGGER_KINDS = setOf(
            SourceFailureKind.ACCESS_DENIED,
            SourceFailureKind.CAPTCHA,
            SourceFailureKind.INVALID_RESPONSE,
        )

        private val DEFAULT_COOLDOWN_MILLIS = Duration.ofMinutes(5).toMillis()
    }
}
