package com.lamprism.stoxio.network.defense

/**
 * Ordered defense steps for one host pattern family.
 *
 * @author RollW
 */
class SourceDefensePlan(
    val hostPatterns: List<String>,
    val steps: List<DefenseStep>,
    val specializedDefense: SiteDefense? = null,
) {

    init {
        require(hostPatterns.isNotEmpty()) {
            "hostPatterns must not be empty"
        }
    }

    fun matches(host: String): Boolean {
        val normalized = host.lowercase()
        return hostPatterns.any { pattern -> matchesPattern(normalized, pattern.lowercase()) }
    }

    fun specificity(): Int {
        return hostPatterns.maxOf { pattern -> pattern.length }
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

        @JvmStatic
        fun forHosts(hostPatterns: List<String>, steps: List<DefenseStep>): SourceDefensePlan =
            SourceDefensePlan(hostPatterns, steps)

        @JvmStatic
        fun universal(steps: List<DefenseStep>): SourceDefensePlan =
            SourceDefensePlan(listOf(WILDCARD), steps)
    }
}
