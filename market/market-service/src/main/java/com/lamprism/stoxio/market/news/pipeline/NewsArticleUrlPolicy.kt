package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.network.http.ExternalUrlPolicy
import java.net.URI

/**
 * Guards server-side article fetching from private-network and non-web targets.
 *
 * @author RollW
 */
class NewsArticleUrlPolicy {
    private val externalUrlPolicy = ExternalUrlPolicy()

    fun resolveAllowed(rawUrl: String?): URI? = externalUrlPolicy.resolveAllowed(rawUrl)

    fun resolveAllowedRedirect(current: URI, location: String?): URI? =
        externalUrlPolicy.resolveAllowedRedirect(current, location)
}
