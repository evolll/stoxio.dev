package com.lamprism.stoxio.market.news.query

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.MarketNewsQuery
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsSearchFilter
import com.lamprism.stoxio.market.news.NewsSearchProvider
import com.lamprism.stoxio.market.news.collector.NewsAggregator
import com.lamprism.stoxio.market.news.persistence.MarketNewsEntity.Companion.toEntity
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import com.lamprism.stoxio.market.news.persistence.MarketNewsSymbolEntity
import com.lamprism.stoxio.market.news.persistence.MarketNewsSymbolRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Read-side news API backed by persisted data with real-time fallback.
 *
 * Reads from database first. If no data, falls back to a real-time aggregate across all upstream
 * collectors and persists results for future reads.
 *
 * @author RollW
 */
@Service
class MarketNewsQueryImpl(
    private val marketNewsRepository: MarketNewsRepository,
    private val marketNewsSymbolRepository: MarketNewsSymbolRepository,
    private val newsAggregator: NewsAggregator,
    private val newsSearchProvider: NewsSearchProvider,
) : MarketNewsQuery {

    override fun findById(id: String): MarketNews? =
        marketNewsRepository.findById(id).orElse(null)?.toMarketNews()

    override fun recentForSymbol(symbol: String, limit: Int): List<MarketNews> {
        val ids = marketNewsSymbolRepository.newsResourceIdsFor(symbol)
        val stored = marketNewsRepository.recentForSymbol(symbol, ids, limit)
        if (stored.isNotEmpty()) {
            return stored.map { it.toMarketNews(symbol) }
        }
        return fetchStockNewsFallback(symbol, limit)
    }

    override fun recentByCategory(category: NewsCategory, limit: Int): List<MarketNews> {
        val stored = marketNewsRepository.recentByCategory(category, limit)
        if (stored.isNotEmpty()) {
            return stored.map { it.toMarketNews() }
        }
        return fetchCategoryNewsFallback(category, limit)
    }

    override fun searchNews(keyword: String, limit: Int): List<MarketNews> =
        newsSearchProvider.search(keyword, NewsSearchFilter(), limit)

    private fun fetchStockNewsFallback(symbol: String, limit: Int): List<MarketNews> {
        val news = newsAggregator.collectStock(symbol, limit)
        if (news.isEmpty()) {
            logger.warn("No news found for {} across all sources", symbol)
        }
        news.forEach { persistNews(it) }
        return news
    }

    private fun fetchCategoryNewsFallback(category: NewsCategory, limit: Int): List<MarketNews> {
        val news = newsAggregator.collectCategory(category, limit)
        news.forEach { persistNews(it) }
        return news
    }

    private fun persistNews(news: MarketNews) {
        val url = news.url ?: return
        val existing = marketNewsRepository.findByUrl(url)
        val articleId = if (existing == null) {
            marketNewsRepository.save(news.toEntity()).resourceId
        } else {
            if (news.publishedAt.isBefore(existing.publishedAt)) {
                existing.publishedAt = news.publishedAt
                marketNewsRepository.save(existing)
            }
            existing.resourceId
        }
        news.symbol?.let { symbol -> linkSymbol(articleId, symbol) }
    }

    private fun linkSymbol(newsResourceId: String, symbol: String) {
        val existingLinks = marketNewsSymbolRepository.symbolsFor(newsResourceId)
        if (symbol in existingLinks) {
            return
        }
        val link = MarketNewsSymbolEntity().also {
            it.newsResourceId = newsResourceId
            it.symbol = symbol
        }
        runCatching { marketNewsSymbolRepository.save(link) }
            .onFailure { e ->
                logger.debug("News symbol link {}::{} already present: {}", newsResourceId, symbol, e.message)
            }
    }

    companion object {
        private val logger = LoggerFactory.getLogger(MarketNewsQueryImpl::class.java)
    }
}
