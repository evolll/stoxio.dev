package com.lamprism.stoxio.market.collector.eastmoney

import com.github.benmanes.caffeine.cache.Caffeine
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Resolves the EastMoney market prefix for a stock symbol by querying the search suggest API.
 * The result is cached for 1 hour so repeated lookups for the same symbol do not hit upstream.
 *
 * @author RollW
 */
@Component
class ExchangeResolver(
    private val discoveryClient: EastMoneyDiscoveryClient,
    private val objectMapper: ObjectMapper,
) {

    private val cache = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(1))
        .maximumSize(10_000)
        .build<String, String>()

    /**
     * Returns the full secid for [symbol] (e.g. "105.AAPL" for NASDAQ, "100.NDX" for an index).
     * Falls back to "105.{symbol}" (NASDAQ) when the symbol is not found.
     *
     * @param preferIndex when true, prefer the UniversalIndex classification over other matches
     */
    fun resolveSecid(symbol: String, preferIndex: Boolean = false): String {
        val cacheKey = if (preferIndex) "IDX:${symbol.uppercase()}" else symbol.uppercase()
        return cache.get(cacheKey) { _ -> fetchSecid(symbol.uppercase(), preferIndex) }
    }

    /**
     * Returns the market prefix only (e.g. "105", "1", "2").
     */
    fun resolve(symbol: String): String {
        val secid = resolveSecid(symbol)
        return secid.substringBefore(".")
    }

    private fun fetchSecid(symbol: String, preferIndex: Boolean): String {
        val body = runCatching {
            discoveryClient.search(symbol, 10)
        }.getOrNull() ?: return "$NASDAQ_PREFIX.$symbol"
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return "$NASDAQ_PREFIX.$symbol"
        val data = root.path("QuotationCodeTable").path("Data")
        if (!data.isArray || data.isEmpty) {
            return "$NASDAQ_PREFIX.$symbol"
        }

        val candidates = data.filter { it.path("Code").asString("") == symbol }
        if (candidates.isEmpty()) {
            return "$NASDAQ_PREFIX.$symbol"
        }

        if (preferIndex) {
            val indexMatch = candidates.firstOrNull {
                it.path("Classify").asString("") == "UniversalIndex" ||
                        it.path("SecurityType").asString("") == "11" ||
                        it.path("QuoteID").asString("").startsWith("100.")
            }
            if (indexMatch != null) {
                val quoteId = indexMatch.path("QuoteID").asString("")
                if (quoteId.isNotEmpty()) {
                    return quoteId
                }
            }
        }

        val match = candidates.first()
        val quoteId = match.path("QuoteID").asString("")
        if (quoteId.isNotEmpty()) {
            return quoteId
        }
        return "$NASDAQ_PREFIX.$symbol"
    }

    companion object {
        private val logger = LoggerFactory.getLogger(ExchangeResolver::class.java)
        private const val NASDAQ_PREFIX = "105"
    }
}
