package com.lamprism.stoxio.market.news.query

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import com.lamprism.stoxio.market.news.persistence.MarketNewsSymbolRepository
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * Lightweight refresh gate for on-demand news collection.
 *
 * @author RollW
 */
@Component
class NewsRefreshGateImpl(
    private val marketNewsRepository: MarketNewsRepository,
    private val marketNewsSymbolRepository: MarketNewsSymbolRepository,
) : NewsRefreshGate {

    private val attempts = ConcurrentHashMap<String, RefreshAttempt>()

    override fun canRefreshStock(symbol: String): Boolean {
        val lookupSymbols = stockLookupSymbols(symbol)
        val newsResourceIds = lookupSymbols
            .flatMap { lookupSymbol -> marketNewsSymbolRepository.newsResourceIdsFor(lookupSymbol) }
            .distinct()
        val latestCreatedAt = marketNewsRepository.latestCreatedAtForResourceIds(newsResourceIds)
        return canRefresh(keyOf(STOCK_SCOPE, symbol.trim()), latestCreatedAt)
    }

    override fun canRefreshCategory(category: NewsCategory): Boolean {
        val latestCreatedAt = marketNewsRepository.latestCreatedAtForCategory(category)
        return canRefresh(keyOf(CATEGORY_SCOPE, category.name), latestCreatedAt)
    }

    override fun recordStockRefresh(symbol: String, collectedItemCount: Int) {
        recordRefresh(keyOf(STOCK_SCOPE, symbol.trim()), collectedItemCount)
    }

    override fun recordCategoryRefresh(category: NewsCategory, collectedItemCount: Int) {
        recordRefresh(keyOf(CATEGORY_SCOPE, category.name), collectedItemCount)
    }

    private fun canRefresh(key: String, latestCreatedAt: Instant?): Boolean {
        val now = Instant.now()
        if (latestCreatedAt != null && latestCreatedAt.isAfter(now.minus(MAX_STORED_NEWS_AGE))) {
            return false
        }
        val attempt = attempts[key] ?: return true
        return attempt.nextAllowedAt().isBefore(now)
    }

    private fun recordRefresh(key: String, collectedItemCount: Int) {
        attempts[key] = RefreshAttempt(Instant.now(), collectedItemCount)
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

    private fun keyOf(scope: String, scopeKey: String): String {
        return "$scope:$scopeKey"
    }

    private data class RefreshAttempt(
        val attemptedAt: Instant,
        val collectedItemCount: Int,
    ) {

        fun nextAllowedAt(): Instant {
            val interval = if (collectedItemCount > 0) {
                USEFUL_REFRESH_INTERVAL
            } else {
                EMPTY_REFRESH_RETRY_INTERVAL
            }
            return attemptedAt.plus(interval)
        }
    }

    companion object {
        private const val STOCK_SCOPE = "stock"
        private const val CATEGORY_SCOPE = "category"
        private val MAX_STORED_NEWS_AGE: Duration = Duration.ofMinutes(20)
        private val USEFUL_REFRESH_INTERVAL: Duration = Duration.ofMinutes(15)
        private val EMPTY_REFRESH_RETRY_INTERVAL: Duration = Duration.ofMinutes(3)
    }
}
