package com.lamprism.stoxio.market.news.query

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.MarketNewsQuery
import com.lamprism.stoxio.market.news.NewsCollection
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsSearchFilter
import com.lamprism.stoxio.market.news.NewsSearchProvider
import com.lamprism.stoxio.market.news.persistence.MarketNewsEntity
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import com.lamprism.stoxio.market.news.persistence.MarketNewsSymbolRepository
import org.springframework.stereotype.Service

/**
 * Read-side news API backed by persisted data with real-time fallback.
 *
 * Reads from database first. First-page reads refresh stale on-demand data through the collection
 * seam, then re-read storage so callers see newly persisted items without duplicating write logic.
 *
 * @author RollW
 */
@Service
class MarketNewsQueryImpl(
    private val marketNewsRepository: MarketNewsRepository,
    private val marketNewsSymbolRepository: MarketNewsSymbolRepository,
    private val newsCollection: NewsCollection,
    private val newsRefreshGate: NewsRefreshGate,
    private val newsSearchProvider: NewsSearchProvider,
) : MarketNewsQuery {

    override fun findById(id: String): MarketNews? =
        marketNewsRepository.findByResourceId(id)?.toMarketNews()

    override fun recentForSymbol(symbol: String, pageRequest: PageRequest): Page<MarketNews> {
        val lookupSymbols = stockLookupSymbols(symbol)
        var stored = storedForSymbol(lookupSymbols, pageRequest)
        if (pageRequest.page > 0) {
            return stored.map { it.toMarketNews(symbol) }
        }
        val live = refreshStockNews(symbol, pageRequest)
        stored = storedForSymbol(lookupSymbols, pageRequest)
        if (stored.total > 0) {
            return stored.map { it.toMarketNews(symbol) }
        }
        return pageOf(live, pageRequest)
    }

    override fun recentByCategory(category: NewsCategory, pageRequest: PageRequest): Page<MarketNews> {
        var stored = marketNewsRepository.recentByCategory(category, pageRequest)
        if (pageRequest.page > 0) {
            return stored.map { it.toMarketNews() }
        }
        val live = refreshCategoryNews(category, pageRequest)
        stored = marketNewsRepository.recentByCategory(category, pageRequest)
        if (stored.total > 0) {
            return stored.map { it.toMarketNews() }
        }
        return pageOf(live, pageRequest)
    }

    override fun searchNews(keyword: String, pageRequest: PageRequest): Page<MarketNews> {
        return newsSearchProvider.search(keyword, NewsSearchFilter(), pageRequest)
    }

    private fun storedForSymbol(symbols: Collection<String>, pageRequest: PageRequest): Page<MarketNewsEntity> {
        val ids = symbols.flatMap { marketNewsSymbolRepository.newsResourceIdsFor(it) }.distinct()
        return marketNewsRepository.recentForSymbol(ids, pageRequest)
    }

    private fun refreshStockNews(
        symbol: String,
        pageRequest: PageRequest,
    ): List<MarketNews> {
        if (!newsRefreshGate.canRefreshStock(symbol)) {
            return emptyList()
        }
        return runCatching { newsCollection.collectStock(symbol, onDemandLimit(pageRequest)) }
            .onSuccess { items -> newsRefreshGate.recordStockRefresh(symbol, items.size) }
            .onFailure { newsRefreshGate.recordStockRefresh(symbol, 0) }
            .getOrDefault(emptyList())
    }

    private fun refreshCategoryNews(
        category: NewsCategory,
        pageRequest: PageRequest,
    ): List<MarketNews> {
        if (!newsRefreshGate.canRefreshCategory(category)) {
            return emptyList()
        }
        return runCatching { newsCollection.collectCategory(category, onDemandLimit(pageRequest)) }
            .onSuccess { items -> newsRefreshGate.recordCategoryRefresh(category, items.size) }
            .onFailure { newsRefreshGate.recordCategoryRefresh(category, 0) }
            .getOrDefault(emptyList())
    }

    private fun stockLookupSymbols(symbol: String): List<String> {
        val normalized = symbol.trim()
        val instrumentId = runCatching { InstrumentId.parse(normalized) }.getOrNull()
        val code = instrumentId?.code
        if (code.isNullOrBlank() || code == normalized) {
            return listOf(normalized)
        }
        return listOf(normalized, code)
    }

    private fun onDemandLimit(pageRequest: PageRequest): Int {
        return pageRequest.size.coerceIn(MIN_ON_DEMAND_LIMIT, MAX_ON_DEMAND_LIMIT)
    }

    private fun pageOf(news: List<MarketNews>, pageRequest: PageRequest): Page<MarketNews> {
        val content = news.take(pageRequest.size)
        return Page(content, pageRequest.page, pageRequest.size, content.size.toLong())
    }

    companion object {
        private const val MIN_ON_DEMAND_LIMIT = 8
        private const val MAX_ON_DEMAND_LIMIT = 20
    }
}
