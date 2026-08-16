package com.lamprism.stoxio.network.defense

/**
 * Matches host names against the wildcard patterns used by site defenses.
 *
 * A pattern can be an exact host or a `*.` suffix wildcard, for example `*.example.com`.
 *
 * @author RollW
 */
class HostPatternMatcher(
    hostPatterns: List<String>,
) {

    private val normalizedPatterns = hostPatterns.map { pattern -> pattern.lowercase() }

    fun matches(host: String): Boolean {
        val normalized = host.lowercase()
        return normalizedPatterns.any { pattern -> matchesPattern(normalized, pattern) }
    }

    private fun matchesPattern(host: String, pattern: String): Boolean {
        if (pattern == WILDCARD) {
            return true
        }
        if (pattern.startsWith(WILDCARD_SUFFIX)) {
            val suffix = pattern.substring(1)
            return host == suffix.substring(1) || host.endsWith(suffix)
        }
        return host == pattern
    }

    companion object {
        const val WILDCARD = "*"
        private const val WILDCARD_SUFFIX = "*."
    }
}
