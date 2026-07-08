package com.lamprism.stoxio.market.news.pipeline

import org.springframework.stereotype.Component

/**
 * Built-in source reputation table for the market news pipeline.
 *
 * @author RollW
 */
@Component
class NewsSourceReputationImpl : NewsSourceReputation {
    override fun priorityOf(source: String): Int =
        profileOf(source).priority

    override fun acceptsShortSummary(source: String): Boolean =
        profileOf(source).acceptsShortSummary

    private fun profileOf(source: String): SourceProfile =
        SOURCE_PROFILE_BY_NAME[canonicalSourceName(source)] ?: FALLBACK_PROFILE

    private fun canonicalSourceName(source: String): String =
        source.substringBefore('/').lowercase()

    private data class SourceProfile(
        val priority: Int,
        val acceptsShortSummary: Boolean = false,
    )

    companion object {
        private val FALLBACK_PROFILE = SourceProfile(priority = 0)

        private val SOURCE_PROFILE_BY_NAME = mapOf(
            "xinhua" to SourceProfile(priority = 100),
            "cninfo" to SourceProfile(priority = 95, acceptsShortSummary = true),
            "people" to SourceProfile(priority = 90),
            "eastmoney" to SourceProfile(priority = 80),
            "sina" to SourceProfile(priority = 70),
            "rss" to SourceProfile(priority = 60),
            "finnhub" to SourceProfile(priority = 50, acceptsShortSummary = true),
            "googlenews" to SourceProfile(priority = 40),
            "sec" to SourceProfile(priority = 30, acceptsShortSummary = true),
            "gdelt" to SourceProfile(priority = 20),
            "yahoo" to SourceProfile(priority = 10, acceptsShortSummary = true),
        )
    }
}
