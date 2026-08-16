package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.common.content.ReadableContentExtractor
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.processor.NewsPublishedTimeExtractor
import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.http.ExternalHttpChannelSpec
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import java.net.URI
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Service

/**
 * Fetches and normalizes full article bodies only for the final news items selected for storage.
 *
 * @author RollW
 */
@Service
@Order(40)
class NewsContentProcessingStage(
    private val sourceDefenseChain: SourceDefenseChain,
    private val articleRedirectResolvers: List<NewsArticleRedirectResolver>,
    private val contentExtractor: ReadableContentExtractor,
) : NewsPipelineStage {

    private val newsPublishedTimeExtractor = NewsPublishedTimeExtractor()
    private val newsArticleUrlPolicy = NewsArticleUrlPolicy()

    override fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        return items.map { item -> process(item) }
    }

    private fun process(item: MarketNews): MarketNews {
        val fallback = fallbackContent(item)
        val fetched = fetchArticle(item.url)
        val content = fetched?.content?.takeIf { it.isNotBlank() } ?: fallback
        val resolvedUrl = fetched?.uri?.toString() ?: item.url
        return item.copy(
            content = content,
            summary = summarize(content),
            url = resolvedUrl,
            publishedAt = fetched?.publishedAt ?: item.publishedAt,
        )
    }

    private fun fetchArticle(url: String?): ProcessedArticle? {
        val uri = newsArticleUrlPolicy.resolveAllowed(url) ?: return null
        val firstArticle = fetchAllowed(uri) ?: return null
        val article = resolveSourceArticle(firstArticle)
        val content = contentExtractor.extract(article.html, article.uri.toString())
        val publishedAt = newsPublishedTimeExtractor.extract(article.html, article.uri.toString())
        return ProcessedArticle(
            uri = article.uri,
            content = content,
            publishedAt = publishedAt,
        )
    }

    private fun resolveSourceArticle(article: FetchedArticle): FetchedArticle {
        val sourceUri = sourceUriOf(article) ?: return article
        val fetchedSource = fetchAllowed(sourceUri)
        return fetchedSource ?: FetchedArticle(sourceUri, "")
    }

    private fun sourceUriOf(article: FetchedArticle): URI? {
        for (resolver in articleRedirectResolvers) {
            val resolved = resolver.resolve(article.uri, article.html) ?: continue
            val allowed = newsArticleUrlPolicy.resolveAllowed(resolved.toString()) ?: continue
            if (allowed != article.uri) {
                return allowed
            }
        }
        return null
    }

    private fun fetchAllowed(uri: URI): FetchedArticle? {
        val request = OutboundHttpRequest(
            uri = uri,
            method = HttpMethod.GET,
            preferredChannelId = ExternalHttpChannelSpec.DIRECT_ID,
            strictChannelId = ExternalHttpChannelSpec.DIRECT_ID,
        )
        return runCatching {
            val response = sourceDefenseChain.execute(request).requireResponse()
            FetchedArticle(uri, response.bodyAsString())
        }.onFailure { e -> logger.debug("Article body fetch failed for {}: {}", uri, e.message) }
            .getOrNull()
    }

    private data class FetchedArticle(
        val uri: URI,
        val html: String,
    )

    private data class ProcessedArticle(
        val uri: URI,
        val content: String?,
        val publishedAt: Instant?,
    )

    private fun fallbackContent(item: MarketNews): String {
        val content = contentExtractor.fallbackText(item.content)
        if (content.isNotEmpty()) {
            return content
        }
        val summary = contentExtractor.fallbackText(item.summary)
        if (summary.isNotEmpty()) {
            return summary
        }
        return item.title.trim()
    }

    private fun summarize(content: String): String {
        val firstLine = content.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: content.trim()
        if (firstLine.length <= SUMMARY_MAX_CHARS) {
            return firstLine
        }
        return firstLine.take(SUMMARY_MAX_CHARS).trimEnd() + "..."
    }

    companion object {
        private val logger = LoggerFactory.getLogger(NewsContentProcessingStage::class.java)
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
        private const val SUMMARY_MAX_CHARS = 120
    }
}
