package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceHealthMonitor
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpChannelRegistry
import org.springframework.stereotype.Component

/**
 * Opens the next request attempt on a different outbound channel after a transport-level failure.
 *
 * The rotation only happens for channel-sensitive failure kinds; authentication failures stay on the
 * current channel because they are unrelated to the exit identity. Strictly pinned requests never
 * rotate because the transport is forced to a single channel. When the request carries a source
 * health context, candidate channels suspended for that source are skipped too. The first failed
 * channel stays pinned on the context for dedicated recovery work.
 *
 * @author RollW
 */
@Component
class RotateChannelStep(
    private val channelRegistry: ExternalHttpChannelRegistry,
    private val sourceHealthMonitor: SourceHealthMonitor,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        if (context.request == null) {
            return DefenseStepResult.CONTINUE
        }
        if (context.request?.strictChannelId != null) {
            return DefenseStepResult.CONTINUE
        }
        val failureKind = context.failureKind ?: return DefenseStepResult.CONTINUE
        if (failureKind !in ROTATABLE_FAILURE_KINDS) {
            return DefenseStepResult.CONTINUE
        }
        val sourceRequestContext = context.request?.sourceRequestContext
        val nextChannel = channelRegistry.selectionOrder()
            .firstOrNull { channel -> isRotationCandidate(context, sourceRequestContext, channel.id) }
            ?: return DefenseStepResult.CONTINUE
        context.rotateTo(nextChannel.id)
        sourceRequestContext?.bindChannel(nextChannel.id)
        return DefenseStepResult.RETRY
    }

    override fun order(): Int = ORDER

    private fun isRotationCandidate(
        context: DefenseContext,
        sourceRequestContext: SourceRequestContext?,
        channelId: String,
    ): Boolean {
        if (context.isChannelAttempted(channelId)) {
            return false
        }
        if (sourceRequestContext == null) {
            return true
        }
        return sourceHealthMonitor.isAvailable(sourceRequestContext.healthKeyForChannel(channelId))
    }

    companion object {
        private const val ORDER = 60
        private val ROTATABLE_FAILURE_KINDS = setOf(
            SourceFailureKind.TRANSIENT,
            SourceFailureKind.RATE_LIMITED,
            SourceFailureKind.ACCESS_DENIED,
            SourceFailureKind.CAPTCHA,
            SourceFailureKind.INVALID_RESPONSE,
        )
    }
}
