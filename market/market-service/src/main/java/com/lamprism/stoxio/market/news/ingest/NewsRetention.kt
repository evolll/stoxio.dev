package com.lamprism.stoxio.market.news.ingest

/**
 * Prunes stale stored news.
 *
 * @author RollW
 */
interface NewsRetention {
    fun prune(): Int
}
