package com.lamprism.stoxio.network.challenge

/**
 * Shared Akamai challenge page markers.
 *
 * @author RollW
 */
class AkamaiChallengeDetector : ChallengeDetector {

    override fun detect(statusCode: Int, body: String): ChallengeSignal? {
        if (statusCode == 403 && ChallengeBodySampler.containsAny(ChallengeBodySampler.sample(body), AKAMAI_MARKERS)) {
            return ChallengeSignal(ChallengeVendor.AKAMAI)
        }
        return null
    }

    companion object {
        private val AKAMAI_MARKERS = listOf(
            "akamai",
            "_abck",
            "access denied",
        )
    }
}
