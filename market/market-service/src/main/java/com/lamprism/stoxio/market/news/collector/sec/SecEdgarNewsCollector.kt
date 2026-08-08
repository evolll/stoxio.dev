package com.lamprism.stoxio.market.news.collector.sec

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import org.jsoup.nodes.Element
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Collects US company filings from SEC EDGAR as news items: the authoritative source for material
 * corporate events (8-K), annual and quarterly reports (10-K/10-Q).
 *
 * This is a per-instrument source: a ticker is resolved to a CIK via [SecTickerCikResolver], then the
 * company's recent 8-K filings are read from the EDGAR Atom feed. Each filing becomes a [MarketNews]
 * whose title is the filing description and whose URL links to the filing index on sec.gov. There is
 * no API key, but every SEC request must carry a descriptive User-Agent (read from config); the
 * collector stands down when that User-Agent is unset or the overseas master switch is off.
 *
 * Supports STOCK (per-instrument) and ANNOUNCEMENT. The broad category feeds return nothing, since EDGAR
 * is inherently company-scoped.
 *
 * @author RollW
 */
@Service
class SecEdgarNewsCollector(
    private val client: SecEdgarClient,
    private val resolver: SecTickerCikResolver,
    private val identifierGenerator: IdentifierGenerator,
    private val configProvider: ConfigProvider,
) : NewsCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(category: NewsCategory): Boolean =
        category in SUPPORTED_CATEGORIES && isEnabled()

    override fun fetchInstrumentNews(
        instrumentCode: String,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> {
        val userAgent = userAgent() ?: return emptyList()
        val safeLimit = limit.coerceIn(0, MAX_ITEMS)
        if (safeLimit == 0) {
            return emptyList()
        }
        val company = resolver.resolve(instrumentCode, userAgent, context) ?: return emptyList()
        val document = client.fetchFilingsFeed(company.cik10, FORM_TYPE, safeLimit, userAgent, context)
        if (document == null) {
            logger.warn("SEC filings feed failed for {} (CIK {})", instrumentCode, company.cik10)
            unavailable()
        }
        return document.select("entry")
            .mapNotNull { entry -> parseEntry(entry, instrumentCode, company.title) }
            .take(safeLimit)
    }

    override fun fetchCategoryNews(
        category: NewsCategory,
        limit: Int,
        context: SourceRequestContext?,
    ): List<MarketNews> = emptyList()

    private fun parseEntry(entry: Element, symbol: String, companyTitle: String): MarketNews? {
        val rawTitle = entry.selectFirst("title")?.text()?.trim().orEmpty()
        if (rawTitle.isEmpty()) {
            return null
        }
        val url = entry.selectFirst("link")?.attr("href")?.trim()?.ifEmpty { null } ?: return null
        val formType = entry.selectFirst("category")?.attr("term")?.trim().orEmpty()
        val summary = entry.selectFirst("summary")?.text()?.trim().orEmpty()
        // Prefix the company so the headline reads as company news rather than a bare form label.
        val title = buildTitle(companyTitle, formType, rawTitle)
        val content = summary.ifEmpty { title }
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = NewsCategory.ANNOUNCEMENT,
            instrumentId = symbol,
            title = title,
            summary = content,
            content = content,
            source = SOURCE_NAME,
            url = url,
            publishedAt = parseUpdated(entry.selectFirst("updated")?.text()?.trim()),
        )
    }

    private fun buildTitle(companyTitle: String, formType: String, rawTitle: String): String {
        val form = formType.ifEmpty { FORM_TYPE }
        return if (companyTitle.isEmpty()) {
            "$form - $rawTitle"
        } else {
            "$companyTitle - $form filing"
        }
    }

    private fun parseUpdated(raw: String?): Instant {
        if (raw.isNullOrBlank()) {
            return Instant.now()
        }
        return runCatching { OffsetDateTime.parse(raw, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant() }
            .getOrElse { Instant.now() }
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED] &&
                !userAgent().isNullOrBlank()
    }

    private fun userAgent(): String? {
        return configProvider[MarketSourceConfigKeys.SEC_USER_AGENT, MarketSourceConfigKeys.DEFAULT_BLANK]
            .takeIf { it.isNotBlank() }
    }

    private fun unavailable(): Nothing {
        throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
    }

    companion object {
        private val logger = LoggerFactory.getLogger(SecEdgarNewsCollector::class.java)
        private const val SOURCE_NAME = "sec"
        private const val MAX_ITEMS = 40
        private const val FORM_TYPE = "8-K"

        private val SUPPORTED_CATEGORIES = setOf(
            NewsCategory.STOCK,
            NewsCategory.ANNOUNCEMENT,
        )
    }
}
