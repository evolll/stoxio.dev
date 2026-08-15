package com.lamprism.stoxio.network.challenge

/**
 * Shared generic captcha markers used by several sites.
 *
 * @author RollW
 */
class GenericCaptchaChallengeDetector : ChallengeDetector {

    override fun detect(statusCode: Int, body: String): ChallengeSignal? {
        if (containsAny(body, CAPTCHA_MARKERS)) {
            return ChallengeSignal(ChallengeVendor.GENERIC_CAPTCHA)
        }
        return null
    }

    private fun containsAny(body: String, markers: List<String>): Boolean =
        markers.any { marker -> body.contains(marker, ignoreCase = true) }

    companion object {
        private val CAPTCHA_MARKERS = listOf(
            "id=\"challenge-form\"",
            "g-recaptcha",
            "h-captcha",
            "captcha-container",
        )
    }
}
