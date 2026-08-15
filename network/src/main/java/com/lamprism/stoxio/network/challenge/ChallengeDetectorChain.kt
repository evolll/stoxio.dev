package com.lamprism.stoxio.network.challenge

import org.springframework.stereotype.Component

/**
 * Runs every registered [ChallengeDetector] in bean order and returns the first signal.
 *
 * @author RollW
 */
@Component
class ChallengeDetectorChain(
    private val detectors: List<ChallengeDetector>,
) {

    fun detectFirst(statusCode: Int, body: String): ChallengeSignal? {
        for (detector in detectors) {
            val signal = detector.detect(statusCode, body)
            if (signal != null) {
                return signal
            }
        }
        return null
    }
}
