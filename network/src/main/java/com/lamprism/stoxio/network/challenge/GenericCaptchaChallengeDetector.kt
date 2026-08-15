package com.lamprism.stoxio.network.challenge

/**
 * Shared generic captcha markers used by several sites.
 *
 * @author RollW
 */
class GenericCaptchaChallengeDetector : ChallengeDetector {

    override fun detect(statusCode: Int, body: String): ChallengeSignal? {
        if (ChallengeBodySampler.containsAny(ChallengeBodySampler.sample(body), CAPTCHA_MARKERS)) {
            return ChallengeSignal(ChallengeVendor.GENERIC_CAPTCHA)
        }
        return null
    }

    companion object {
        private val CAPTCHA_MARKERS = listOf(
            "id=\"challenge-form\"",
            "g-recaptcha",
            "h-captcha",
            "captcha-container",
        )
    }
}
