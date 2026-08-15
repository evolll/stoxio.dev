package com.lamprism.stoxio.network.challenge

/**
 * Shared DataDome challenge page markers.
 *
 * @author RollW
 */
class DataDomeChallengeDetector : ChallengeDetector {

    override fun detect(statusCode: Int, body: String): ChallengeSignal? {
        if (statusCode == 403 && ChallengeBodySampler.sample(body).contains(DATADOME_MARKER, ignoreCase = true)) {
            return ChallengeSignal(ChallengeVendor.DATADOME)
        }
        return null
    }

    companion object {
        private const val DATADOME_MARKER = "datadome"
    }
}
