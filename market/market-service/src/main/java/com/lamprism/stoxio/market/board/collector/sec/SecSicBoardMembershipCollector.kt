package com.lamprism.stoxio.market.board.collector.sec

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.news.collector.sec.SecEdgarClient
import com.lamprism.stoxio.market.news.collector.sec.SecTickerCikResolver
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Maps SEC SIC classifications to Stoxio's cross-market sector taxonomy.
 *
 * @author RollW
 */
@Component
@Order(20)
class SecSicBoardMembershipCollector(
    private val client: SecEdgarClient,
    private val resolver: SecTickerCikResolver,
    private val classificationCatalog: BoardClassificationCatalog,
    private val configProvider: ConfigProvider,
    private val sourceHealth: MarketSourceHealth,
    private val objectMapper: ObjectMapper,
) : BoardMembershipCollector {

    private val profileCache: Cache<String, SicProfile> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(CACHE_TTL_HOURS))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    override val provider: String get() = BoardClassificationCatalog.SEC_PROVIDER

    override fun collect(id: InstrumentId): List<RawBoardMembership> {
        if (id.type != InstrumentType.STOCK || id.region != Region.US || !isEnabled()) {
            return emptyList()
        }
        val profile = profileOf(id.code) ?: return emptyList()
        val sector = classificationCatalog.boardBySic(profile.sic) ?: return emptyList()
        return classificationCatalog.lineageOf(sector)
            .map { board ->
                RawBoardMembership(
                    name = board.displayName,
                    code = board.code,
                    type = board.type,
                )
            }
    }

    private fun profileOf(ticker: String): SicProfile? {
        val key = ticker.trim().uppercase()
        if (key.isEmpty()) {
            return null
        }
        val cached = profileCache.getIfPresent(key)
        if (cached != null) {
            return cached
        }
        val loaded = loadProfile(key) ?: return null
        profileCache.put(key, loaded)
        return loaded
    }

    private fun loadProfile(ticker: String): SicProfile? {
        val userAgent = userAgent() ?: return null
        val permit = sourceHealth.tryAcquire(SOURCE_NAME) ?: return null
        val company = runCatching { resolver.resolve(ticker, userAgent, permit.requestContext) }
            .getOrElse {
                sourceHealth.recordFailure(permit)
                return null
            }
        if (company == null) {
            sourceHealth.recordSuccess(permit)
            return null
        }
        val body = client.fetchSubmission(company.cik10, userAgent, permit.requestContext)
        if (body == null) {
            sourceHealth.recordFailure(permit)
            return null
        }
        val root = runCatching { objectMapper.readTree(body) }
            .getOrElse {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                return null
            }
        val sic = root.path("sic").asString("").trim()
        sourceHealth.recordSuccess(permit)
        if (sic.isEmpty()) {
            return null
        }
        return SicProfile(sic)
    }

    private fun isEnabled(): Boolean {
        return configProvider[
            MarketSourceConfigKeys.OVERSEAS_ENABLED,
            MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED,
        ] &&
                userAgent() != null
    }

    private fun userAgent(): String? {
        return configProvider[MarketSourceConfigKeys.SEC_USER_AGENT, MarketSourceConfigKeys.DEFAULT_BLANK]
            .takeIf { value -> value.isNotBlank() }
    }

    private data class SicProfile(
        val sic: String,
    )

    companion object {
        private const val SOURCE_NAME = "sec-board-classification"
        private const val CACHE_TTL_HOURS = 24L
        private const val CACHE_MAX_SIZE = 5_000L
    }
}
