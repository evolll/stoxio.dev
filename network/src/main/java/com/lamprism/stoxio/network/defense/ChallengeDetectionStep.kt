package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.challenge.ChallengeDetectorChain
import com.lamprism.stoxio.network.challenge.ChallengeVendor
import com.lamprism.stoxio.network.health.SourceFailureKind
import org.springframework.stereotype.Component

/**
 * Chain step that runs the shared challenge detectors over the current response.
 *
 * A detected vendor is recorded on the context as a failure signal so later steps in the same chain
 * (channel rotation, session renewal, dedicated site defense) can react to it.
 *
 * @author RollW
 */
@Component
class ChallengeDetectionStep(
    private val detectorChain: ChallengeDetectorChain,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        val body = context.body ?: return DefenseStepResult.CONTINUE
        if (body.isBlank()) {
            return DefenseStepResult.CONTINUE
        }
        val signal = detectorChain.detectFirst(context.statusCode, body) ?: return DefenseStepResult.CONTINUE
        val failureKind = if (signal.vendor == ChallengeVendor.ACCESS_DENIED_PAGE) {
            SourceFailureKind.ACCESS_DENIED
        } else {
            SourceFailureKind.CAPTCHA
        }
        context.markFailure(failureKind, challengeVendor = signal.vendor.name)
        return DefenseStepResult.COMPLETED
    }
}
