package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureAware
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

/**
 * Terminal failure produced when a caller asks a non-successful [DefenseOutcome] for its response.
 *
 * Carries the classified failure kind and Retry-After so the existing source-health recorders do not
 * need to reclassify transport failures.
 *
 * @author RollW
 */
class DefenseFailureException(
    val outcome: DefenseOutcome,
) : RuntimeException(messageFor(outcome)), SourceFailureAware {

    override val failureKind: SourceFailureKind
        get() = failureKindOf(outcome)

    override val retryAfter: Duration?
        get() = (outcome as? DefenseFailed)?.retryAfter

    private fun failureKindOf(outcome: DefenseOutcome): SourceFailureKind = when (outcome) {
        is DefenseFailed -> outcome.failureKind
        is DefenseDeferred -> SourceFailureKind.CAPTCHA
        is DefenseCleared -> SourceFailureKind.INVALID_RESPONSE
        is DefenseSucceeded, is DefenseRecovered -> SourceFailureKind.TRANSIENT
    }

    companion object {

        private fun messageFor(outcome: DefenseOutcome): String =
            "Source defense chain did not produce a usable response: $outcome"
    }
}
