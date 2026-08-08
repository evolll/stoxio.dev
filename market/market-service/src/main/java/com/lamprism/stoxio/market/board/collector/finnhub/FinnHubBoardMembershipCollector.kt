package com.lamprism.stoxio.market.board.collector.finnhub

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.upstream.finnhub.FinnHubClient
import com.lamprism.stoxio.network.health.SourceFailureKind
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Classifies US stocks through FinnHub's free broad industry profile when SEC SIC is unavailable.
 *
 * @author RollW
 */
@Component
@Order(25)
class FinnHubBoardMembershipCollector(
    private val client: FinnHubClient,
    private val classificationCatalog: BoardClassificationCatalog,
    private val configProvider: ConfigProvider,
    private val sourceHealth: MarketSourceHealth,
    objectMapper: ObjectMapper,
) : BoardMembershipCollector {

    private val parser = FinnHubBoardMembershipParser(objectMapper)

    override val provider: String get() = BoardClassificationCatalog.FINNHUB_PROVIDER

    override fun collect(id: InstrumentId): List<RawBoardMembership> {
        val apiKey = apiKey()
        if (id.type != InstrumentType.STOCK || id.region != Region.US || !isEnabled(apiKey)) {
            return emptyList()
        }
        val permit = sourceHealth.tryAcquire(SOURCE_NAME) ?: return emptyList()
        val body = client.getCompanyProfile(id.code, apiKey, permit.requestContext)
        if (body == null) {
            sourceHealth.recordFailure(permit)
            return emptyList()
        }
        val industry = parser.parseIndustry(body)
        if (industry == null) {
            sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
            return emptyList()
        }
        val sector = classificationCatalog.boardByAlias(
            BoardClassificationCatalog.FINNHUB_INDUSTRY_PROVIDER,
            industry,
        )
        if (sector == null) {
            sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
            return emptyList()
        }
        sourceHealth.recordSuccess(permit)
        return classificationCatalog.lineageOf(sector).map { board ->
            RawBoardMembership(
                name = board.displayName,
                code = board.code,
                type = board.type,
            )
        }
    }

    private fun isEnabled(apiKey: String): Boolean =
        configProvider[
            MarketSourceConfigKeys.OVERSEAS_ENABLED,
            MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED,
        ] && apiKey.isNotEmpty()

    private fun apiKey(): String =
        configProvider[MarketSourceConfigKeys.FINNHUB_API_KEY, MarketSourceConfigKeys.DEFAULT_BLANK].trim()

    companion object {
        private const val SOURCE_NAME = "finnhub-board-classification"
    }
}
