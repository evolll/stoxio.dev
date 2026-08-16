package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.ExternalHttpCookieStoreProvider
import org.springframework.stereotype.Component

/**
 * Drops the host session on the pinned failed channel before warmup or dedicated recovery runs.
 *
 * Cookie removal never crosses proxies: the first failed channel stays frozen on the context.
 *
 * @author RollW
 */
@Component
class RenewSessionStep(
    private val cookieStoreProvider: ExternalHttpCookieStoreProvider,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        val failureKind = context.failureKind ?: return DefenseStepResult.CONTINUE
        if (failureKind !in TRIGGER_KINDS || context.sessionRenewed) {
            return DefenseStepResult.CONTINUE
        }
        val failedChannelId = context.failedChannelId ?: context.channelId
        cookieStoreProvider.removeCookies(failedChannelId, context.host)
        context.markSessionRenewed()
        return DefenseStepResult.CONTINUE
    }

    override fun order(): Int = ORDER

    companion object {
        private const val ORDER = 65
        private val TRIGGER_KINDS = setOf(
            SourceFailureKind.ACCESS_DENIED,
            SourceFailureKind.CAPTCHA,
            SourceFailureKind.INVALID_RESPONSE,
        )
    }
}
