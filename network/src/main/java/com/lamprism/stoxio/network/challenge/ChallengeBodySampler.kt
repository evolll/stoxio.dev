package com.lamprism.stoxio.network.challenge

/**
 * Shared response-body scanning helpers for challenge detectors.
 *
 * @author RollW
 */
object ChallengeBodySampler {

    /**
     * Returns the bounded prefix actually inspected by detectors.
     */
    fun sample(body: String): String =
        if (body.length > MAX_SCAN_CHARS) body.substring(0, MAX_SCAN_CHARS) else body

    /**
     * Whether [body] contains any of [markers], case-insensitively.
     */
    fun containsAny(body: String, markers: List<String>): Boolean =
        markers.any { marker -> body.contains(marker, ignoreCase = true) }

    const val MAX_SCAN_CHARS = 64 * 1024
}
