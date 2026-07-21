package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketClosePolicy
import com.lamprism.stoxio.market.fund.nav.FundNavReader
import com.lamprism.stoxio.market.fund.nav.FundNavSnapshot
import com.lamprism.stoxio.market.quote.persistence.QuoteRepository
import java.time.Duration
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Fund NAV reader backed by EastMoney's fund endpoints.
 *
 * @author RollW
 */
@Service
class EastMoneyFundNavReader(
    private val client: EastMoneyFundClient,
    objectMapper: ObjectMapper,
    private val quoteRepository: QuoteRepository,
    private val marketClosePolicy: MarketClosePolicy,
) : FundNavReader {

    private val parser = EastMoneyFundParser(objectMapper)
    private val snapshotCache: Cache<String, FundNavSnapshot> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(NAV_CACHE_TTL_MINUTES))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    override fun latest(id: InstrumentId): FundNavSnapshot? {
        snapshotCache.getIfPresent(id.canonical)?.let { return it }
        storedSnapshotWhenClosed(id)?.let { snapshot ->
            snapshotCache.put(id.canonical, snapshot)
            return snapshot
        }
        val snapshot = loadLatest(id)
        if (snapshot != null) {
            snapshotCache.put(id.canonical, snapshot)
        }
        return snapshot
    }

    private fun loadLatest(id: InstrumentId): FundNavSnapshot? {
        val fundCode = id.code
        val estimate = runCatching { parser.parseNav(fundCode, client.getEstimate(fundCode)) }
            .getOrNull()
        if (estimate != null) {
            return estimate
        }
        val history = runCatching {
            parser.parseLatestNav(fundCode, client.getNavHistory(fundCode))
        }.getOrNull()
        if (history != null) {
            return history
        }
        val body = runCatching { client.getDailyNav(fundCode, DAILY_NAV_ROWS) }.getOrNull()
            ?: return null
        val dailyNav = parser.parseDailyNav(body) ?: return null
        return FundNavSnapshot(
            name = fundCode,
            nav = dailyNav.nav,
            estimatedNav = null,
            estimatedChangePercent = null,
            navDate = dailyNav.navDate,
        )
    }

    private fun storedSnapshotWhenClosed(id: InstrumentId): FundNavSnapshot? {
        if (!marketClosePolicy.isClosed(id)) {
            return null
        }
        val stored = quoteRepository.latestByCode(id) ?: return null
        if (stored.last.signum() == 0) {
            return null
        }
        return FundNavSnapshot(
            name = id.code,
            nav = stored.last.toDouble(),
            estimatedNav = null,
            estimatedChangePercent = null,
            navDate = stored.tradeDate,
        )
    }

    companion object {
        private const val DAILY_NAV_ROWS = 1
        private const val NAV_CACHE_TTL_MINUTES = 2L
        private const val CACHE_MAX_SIZE = 5_000L
    }
}
