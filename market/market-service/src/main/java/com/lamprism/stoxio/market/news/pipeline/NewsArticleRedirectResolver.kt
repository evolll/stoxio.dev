package com.lamprism.stoxio.market.news.pipeline

import java.net.URI

/**
 * Resolves aggregator article pages to their original source article URL.
 *
 * @author RollW
 */
interface NewsArticleRedirectResolver {

    fun resolve(uri: URI, html: String): URI?
}
