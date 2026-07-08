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
    private val newsRefreshPolicy: NewsRefreshPolicy,
    private val newsSearchProvider: NewsSearchProvider,
) : MarketNewsQuery {

    override fun findById(id: String): MarketNews? =
        marketNewsRepository.findByResourceId(id)?.toMarketNews()

    override fun recentForInstrument(instrumentId: String, pageRequest: PageRequest): Page<MarketNews> {
        val lookupInstrumentIds = instrumentLookupIds(instrumentId)
        var stored = storedForInstrument(lookupInstrumentIds, pageRequest)
        if (pageRequest.page > 0) {
            return stored.map { it.toMarketNews(instrumentId) }
        }
        val live = refreshInstrumentNews(instrumentId, lookupInstrumentIds, pageRequest)
        stored = storedForInstrument(lookupInstrumentIds, pageRequest)
        if (stored.total > 0) {
            return stored.map { it.toMarketNews(instrumentId) }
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

    private fun storedForInstrument(instrumentIds: Collection<String>, pageRequest: PageRequest): Page<MarketNewsEntity> {
        val ids = instrumentIds
            .flatMap { instrumentId -> marketNewsSymbolRepository.newsResourceIdsForInstrument(instrumentId) }
            .distinct()
        return marketNewsRepository.recentForResourceIds(ids, pageRequest)
    }

    private fun refreshInstrumentNews(
        instrumentId: String,
        lookupInstrumentIds: Collection<String>,
        pageRequest: PageRequest,
    ): List<MarketNews> {
        val target = NewsRefreshTarget.Instrument(instrumentId)
        val linkedNewsIds = lookupInstrumentIds
            .flatMap { lookupInstrumentId ->
                marketNewsSymbolRepository.newsResourceIdsForInstrument(lookupInstrumentId)
            }
            .distinct()
        val latestStoredAt = marketNewsRepository.latestCreatedAtForResourceIds(linkedNewsIds)
        if (!newsRefreshPolicy.shouldRefresh(target, latestStoredAt)) {
            return emptyList()
        }
        return runCatching { newsCollection.collectInstrument(instrumentId, onDemandLimit(pageRequest)) }
            .onSuccess { items -> newsRefreshPolicy.recordRefresh(target, items.size) }
            .onFailure { newsRefreshPolicy.recordRefresh(target, 0) }
            .getOrDefault(emptyList())
    }

    private fun refreshCategoryNews(
        category: NewsCategory,
        pageRequest: PageRequest,
    ): List<MarketNews> {
        val target = NewsRefreshTarget.Category(category)
        val latestStoredAt = marketNewsRepository.latestCreatedAtForCategory(category)
        if (!newsRefreshPolicy.shouldRefresh(target, latestStoredAt)) {
            return emptyList()
        }
        return runCatching { newsCollection.collectCategory(category, onDemandLimit(pageRequest)) }
            .onSuccess { items -> newsRefreshPolicy.recordRefresh(target, items.size) }
            .onFailure { newsRefreshPolicy.recordRefresh(target, 0) }
            .getOrDefault(emptyList())
    }

    private fun instrumentLookupIds(instrumentId: String): List<String> {
        val normalized = instrumentId.trim()
        val parsedInstrumentId = runCatching { InstrumentId.parse(normalized) }.getOrNull()
        val code = parsedInstrumentId?.code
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
