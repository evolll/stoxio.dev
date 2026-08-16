package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import org.springframework.stereotype.Component

/**
 * Runs the site-specific lightweight preflight before recovery attempts.
 *
 * The first attempt skips preflight so request hot paths are not doubled by checkuser or crumb
 * requests. From the second attempt on, a blocked pinned channel stops transport execution and lets
 * rotation and dedicated defense steps recover it.
 *
 * @author RollW
 */
@Component
class PreflightStep(
    private val siteDefenseRegistry: SiteDefenseRegistry,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        if (context.request == null || context.attempt <= FIRST_ATTEMPT) {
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
                context.markFailure(SourceFailureKind.CAPTCHA)
                DefenseStepResult.CONTINUE
            }
        }
    }

    override fun order(): Int = ORDER

    companion object {
        private const val ORDER = 25
        private const val FIRST_ATTEMPT = 1
    }
}
