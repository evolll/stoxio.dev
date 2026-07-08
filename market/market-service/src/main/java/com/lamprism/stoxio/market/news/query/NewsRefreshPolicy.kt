package com.lamprism.stoxio.market.news.query

import java.time.Instant

/**
 * Decides whether an on-demand news refresh should run for a first-page read.
 *
 * @author RollW
 */
interface NewsRefreshPolicy {

    fun shouldRefresh(target: NewsRefreshTarget, latestStoredAt: Instant?): Boolean

    fun recordRefresh(target: NewsRefreshTarget, collectedItemCount: Int)
}
