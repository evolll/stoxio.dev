package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import org.springframework.stereotype.Component

/**
 * Warms a low-risk landing page on the pinned failed channel before a same-channel retry.
 *
 * The warmup runs at most once per chain and uses the site defense selected for the host. Success is
 * recorded on the context for [DelayRetryStep]; failure leaves the remaining recovery steps in place.
 *
 * @author RollW
 */
@Component
class WarmupStep(
    private val channelBoundHttpClient: ChannelBoundHttpClient,
    private val siteDefenseRegistry: SiteDefenseRegistry,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        val failureKind = context.failureKind ?: return DefenseStepResult.CONTINUE
        if (failureKind !in TRIGGER_KINDS || context.warmupAttempted) {
            return DefenseStepResult.CONTINUE
        }
        val defense = siteDefenseRegistry.first(context.host)
        val warmupUrls = defense.warmupUrls()
        if (warmupUrls.isEmpty()) {
            return DefenseStepResult.CONTINUE
        }
        val failedChannelId = context.failedChannelId ?: context.channelId
        val succeeded = SiteWarmupRecovery.warmup(channelBoundHttpClient, failedChannelId, warmupUrls)
        context.markWarmupAttempted(succeeded)
        return DefenseStepResult.CONTINUE
    }

    override fun order(): Int = ORDER

    companion object {
        private const val ORDER = 67
        private val TRIGGER_KINDS = setOf(
            SourceFailureKind.ACCESS_DENIED,
            SourceFailureKind.CAPTCHA,
            SourceFailureKind.INVALID_RESPONSE,
        )
    }
}
