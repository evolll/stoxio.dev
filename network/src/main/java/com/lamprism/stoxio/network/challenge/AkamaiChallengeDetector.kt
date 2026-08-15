package com.lamprism.stoxio.network.challenge

/**
 * Shared Akamai challenge page markers.
 *
 * @author RollW
 */
class AkamaiChallengeDetector : ChallengeDetector {

    override fun detect(statusCode: Int, body: String): ChallengeSignal? {
        if (statusCode == 403 && containsAny(body, AKAMAI_MARKERS)) {
            return ChallengeSignal(ChallengeVendor.AKAMAI)
        }
        return null
    }

    private fun containsAny(body: String, markers: List<String>): Boolean =
        markers.any { marker -> body.contains(marker, ignoreCase = true) }

    companion object {
        private val AKAMAI_MARKERS = listOf(
            "akamai",
            "_abck",
            "access denied",
        )
    }
}
