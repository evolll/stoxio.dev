package com.lamprism.stoxio.market.news.pipeline

/**
 * Source-level reputation used by news pipeline stages.
 *
 * @author RollW
 */
interface NewsSourceReputation {
    fun priorityOf(source: String): Int

    fun acceptsShortSummary(source: String): Boolean
}
