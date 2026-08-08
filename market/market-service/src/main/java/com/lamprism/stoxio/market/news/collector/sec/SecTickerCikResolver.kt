package com.lamprism.stoxio.market.news.collector.sec

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Resolves a US stock ticker to its zero-padded 10-digit SEC CIK and registered company title.
 *
 * The SEC publishes the full ticker-to-CIK table as one small JSON document. It changes rarely, so
 * the parsed map is cached for a day behind a single key and refreshed on miss — the same
 * load-and-cache shape used elsewhere (for example the candle series cache in MarketQueryImpl). A
 * lookup never hits the network once the table is warm.
 *
 * @author RollW
 */
@Component
class SecTickerCikResolver(
    private val client: SecEdgarClient,
    private val objectMapper: ObjectMapper,
) {

    private val tableCache: Cache<String, Map<String, Company>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(TABLE_TTL_HOURS))
        .maximumSize(1)
        .build()

    /**
     * Returns the [Company] (CIK + title) for [ticker], or null when the ticker is unknown or the
     * table cannot be loaded. [userAgent] is required for the SEC fetch.
     */
    fun resolve(ticker: String, userAgent: String, context: SourceRequestContext? = null): Company? {
        val table = tableCache.get(TABLE_KEY) { loadTable(userAgent, context) }
        if (table.isEmpty()) {
            tableCache.invalidate(TABLE_KEY)
            error("SEC ticker table is unavailable.")
        }
        return table[ticker.trim().uppercase()]
    }

    private fun loadTable(userAgent: String, context: SourceRequestContext?): Map<String, Company> {
        val body = client.fetchTickerTable(userAgent, context)
        if (body == null) {
            logger.warn("SEC ticker table fetch failed")
            return emptyMap()
        }
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyMap()
        val table = HashMap<String, Company>()
        // The document is a JSON object keyed by row index; each value carries cik_str/ticker/title.
        for (node in root) {
            val ticker = node.path("ticker").asString("").trim().uppercase()
            val cik = node.path("cik_str").asLong(0L)
            if (ticker.isEmpty() || cik <= 0) {
                continue
            }
            val title = node.path("title").asString("").trim()
            table[ticker] = Company(cik10 = cik.toString().padStart(CIK_WIDTH, '0'), title = title)
        }
        logger.info("SEC ticker table loaded: {} tickers", table.size)
        return table
    }

    /**
     * A resolved SEC company.
     *
     * @param cik10 the CIK zero-padded to 10 digits, the form the EDGAR browse endpoint expects
     * @param title the registered company name
     */
    data class Company(
        val cik10: String,
        val title: String,
    )

    companion object {
        private val logger = LoggerFactory.getLogger(SecTickerCikResolver::class.java)
        private const val TABLE_TTL_HOURS = 24L
        private const val TABLE_KEY = "company_tickers"
        private const val CIK_WIDTH = 10
    }
}
