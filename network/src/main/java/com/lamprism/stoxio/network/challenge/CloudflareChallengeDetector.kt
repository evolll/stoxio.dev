package com.lamprism.stoxio.network.challenge

/**
 * Shared Cloudflare challenge page markers.
 *
 * @author RollW
 */
class CloudflareChallengeDetector : ChallengeDetector {

    override fun detect(statusCode: Int, body: String): ChallengeSignal? {
        if (statusCode == 403 && ChallengeBodySampler.containsAny(ChallengeBodySampler.sample(body), CLOUDFLARE_MARKERS)) {
            return ChallengeSignal(ChallengeVendor.CLOUDFLARE)
        }
        return null
    }

    companion object {
        private val CLOUDFLARE_MARKERS = listOf(
            "just a moment",
            "cf-chl",
            "challenge-platform",
            "checking your browser",
        )
    }
}
