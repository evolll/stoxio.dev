package com.lamprism.stoxio.network.challenge

/**
 * Detects one anti-bot challenge vendor in a response body.
 *
 * @author RollW
 */
interface ChallengeDetector {

    fun detect(statusCode: Int, body: String): ChallengeSignal?
}
