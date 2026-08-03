package com.lamprism.stoxio.market.news.ingest

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsIngestion
import com.lamprism.stoxio.market.news.persistence.MarketNewsEntity
import com.lamprism.stoxio.market.news.persistence.MarketNewsEntity.Companion.toEntity
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import com.lamprism.stoxio.market.news.persistence.MarketNewsSymbolEntity
import com.lamprism.stoxio.market.news.persistence.MarketNewsSymbolRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Persists collected news idempotently, the single write path shared by the scheduled collector and
 * the on-demand agent fallback.
 *
 * Idempotency is by URL: an article whose URL is already stored is not inserted again, and an item
 * without a URL is skipped (it cannot be deduplicated or linked). When an existing article is seen
 * with an earlier publish time the stored time is corrected. Instrument associations are written to
 * the join table so one article maps to many instruments without row duplication.
 *
 * @author RollW
 */
@Service
class NewsIngestionImpl(
    private val marketNewsRepository: MarketNewsRepository,
    private val marketNewsSymbolRepository: MarketNewsSymbolRepository,
) : NewsIngestion {

    @Transactional
    override fun ingest(items: List<MarketNews>): Int {
        val existingByUrl = HashMap<String, MarketNewsEntity>()
        val linkedInstrumentsByNews = HashMap<String, MutableSet<String>>()
        var stored = 0
        for (item in items) {
            if (persist(item, existingByUrl, linkedInstrumentsByNews)) {
                stored++
            }
        }
        return stored
    }

    /**
     * Persists one item, returning true when it was newly inserted. An item without a URL is skipped.
     */
    private fun persist(
        news: MarketNews,
        existingByUrl: MutableMap<String, MarketNewsEntity>,
        linkedInstrumentsByNews: MutableMap<String, MutableSet<String>>,
    ): Boolean {
        val url = news.url ?: return false
        val existing = existingByUrl[url] ?: marketNewsRepository.findByUrl(url)
        val newlyStored: Boolean
        val articleId = if (existing == null) {
            newlyStored = true
            val saved = marketNewsRepository.save(news.toEntity())
            existingByUrl[url] = saved
            saved.resourceId
        } else {
            newlyStored = false
            existingByUrl[url] = existing
            updateExisting(existing, news)
            existing.resourceId
        }
        news.instrumentId?.let { instrumentId ->
            linkInstrument(articleId, instrumentId, linkedInstrumentsByNews)
        }
        return newlyStored
    }

    private fun updateExisting(existing: MarketNewsEntity, news: MarketNews) {
        var changed = false
        if (news.publishedAt.isBefore(existing.publishedAt)) {
            existing.publishedAt = news.publishedAt
            changed = true
        }
        if (changed) {
            marketNewsRepository.save(existing)
        }
    }

    private fun linkInstrument(
        newsResourceId: String,
        instrumentId: String,
        linkedInstrumentsByNews: MutableMap<String, MutableSet<String>>,
    ) {
        val existingLinks = linkedInstrumentsByNews.getOrPut(newsResourceId) {
            marketNewsSymbolRepository.instrumentIdsFor(newsResourceId).toMutableSet()
        }
        if (!existingLinks.add(instrumentId)) {
            return
        }
        val link = MarketNewsSymbolEntity().also {
            it.newsResourceId = newsResourceId
            it.instrumentId = instrumentId
        }
        runCatching { marketNewsSymbolRepository.save(link) }
            .onFailure { e ->
                existingLinks.remove(instrumentId)
                logger.debug("News instrument link {}::{} already present: {}", newsResourceId, instrumentId, e.message)
            }
    }

    companion object {
        private val logger = LoggerFactory.getLogger(NewsIngestionImpl::class.java)
    }
}
