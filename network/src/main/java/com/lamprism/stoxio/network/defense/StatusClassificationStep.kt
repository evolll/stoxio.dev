package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.SourceHttpException
import java.time.Duration
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component

/**
 * Classifies the raw transport status before challenge detection and recovery steps run.
 *
 * A 2xx status marks the run succeeded and lets later steps no-op so the final health step can still
 * run. Other statuses are mapped to a [SourceFailureKind] so the remaining route can rotate channels,
 * renew the session, or run dedicated site defenses.
 *
 * @author RollW
 */
@Component
class StatusClassificationStep : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        if (context.request == null || context.response == null || context.failureKind != null) {
            return DefenseStepResult.CONTINUE
        }
        val response = context.response ?: return DefenseStepResult.CONTINUE
        if (response.statusCode in SUCCESS_STATUS_RANGE) {
            context.markSucceeded()
            return DefenseStepResult.CONTINUE
        }
        context.markFailure(
            SourceHttpException.failureKindFor(response.statusCode),
            retryAfter(response.headers),
        )
        return DefenseStepResult.CONTINUE
    }

    override fun order(): Int = ORDER

    private fun retryAfter(headers: HttpHeaders): Duration? =
        headers.getFirst(HttpHeaders.RETRY_AFTER)
            ?.trim()
            ?.toLongOrNull()
            ?.takeIf { seconds -> seconds >= 0 }
            ?.let(Duration::ofSeconds)

    companion object {
        private const val ORDER = 40
        private val SUCCESS_STATUS_RANGE = 200..299
    }
}
