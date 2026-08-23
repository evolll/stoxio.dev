package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Clock
import java.util.concurrent.Executor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component

/**
 * Chain step that runs the site-specific defense selected for the target host.
 *
 * Heavy unblock work is submitted to the application executor and the run is marked DEFERRED, so a
 * captcha solve never blocks the request hot path. A per-site and per-channel guard prevents this
 * step and the background coordinator from starting duplicate unblock attempts.
 *
 * @author RollW
 */
@Component
class DedicatedSiteDefenseStep(
    private val siteDefenseRegistry: SiteDefenseRegistry,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
    clock: Clock,
) : DefenseStep {

    private val attemptGuard = ChannelAttemptGuard(clock, SiteDefense.DEFAULT_COOLDOWN_MILLIS)

    override fun execute(context: DefenseContext): DefenseStepResult {
        val failureKind = context.failureKind ?: return DefenseStepResult.CONTINUE
        if (failureKind !in TRIGGER_KINDS) {
            return DefenseStepResult.CONTINUE
        }
        val defense = siteDefenseRegistry.first(context.host)
        if (!defense.supports(context.host)) {
            return DefenseStepResult.CONTINUE
        }
        val failedChannelId = context.failedChannelId ?: context.channelId
        return when (defense.preflight(failedChannelId, context.host)) {
            SiteDefensePreflightResult.READY -> DefenseStepResult.CONTINUE
            SiteDefensePreflightResult.UNBLOCKING -> {
                context.markDeferred()
                DefenseStepResult.COMPLETED
            }
            SiteDefensePreflightResult.BLOCKED -> {
                submitUnblock(defense, context)
                context.markDeferred()
                DefenseStepResult.COMPLETED
            }
        }
    }

    private fun submitUnblock(defense: SiteDefense, context: DefenseContext) {
        val channelId = context.failedChannelId ?: context.channelId
        val host = context.host
        val guardKey = guardKeyOf(host, channelId)
        if (!attemptGuard.tryStart(guardKey, defense.cooldownMillis())) {
            return
        }
        executor.execute {
            try {
                runCatching {
                    defense.unblock(channelId, host)
                }.onFailure { cause ->
                    logger.warn(
                        "Site defense unblock failed: host={}, channel={}, reason={}",
                        host,
                        channelId,
                        cause.message ?: cause.javaClass.simpleName,
                    )
                }
            } finally {
                attemptGuard.finish(guardKey)
            }
        }
    }

    private fun guardKeyOf(host: String, channelId: String): String =
        "$host:$channelId"

    override fun order(): Int = ORDER

    companion object {
        private val logger = LoggerFactory.getLogger(DedicatedSiteDefenseStep::class.java)
        private const val ORDER = 70

        private val TRIGGER_KINDS = setOf(
            SourceFailureKind.ACCESS_DENIED,
            SourceFailureKind.CAPTCHA,
            SourceFailureKind.INVALID_RESPONSE,
        )
    }
}
