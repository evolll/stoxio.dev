package com.lamprism.stoxio.market.quote.collector.dexscreener

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.quote.Quote
import java.time.Instant
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Selects and validates a usable on-chain pair from a DEX Screener search response.
 *
 * Pair search can return similarly named tokens on several chains. A matching base token is
 * required, stablecoin-quoted pairs are preferred, and liquidity plus recent volume break ties.
 * This avoids treating an arbitrary low-liquidity symbol collision as the requested instrument.
 *
 * @author RollW
 */
class DexScreenerQuoteParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseQuote(instrumentCode: String, body: String): Quote? {
        return parseQuote(instrumentCode, body.toByteArray(Charsets.UTF_8))
    }

    fun parseQuote(instrumentCode: String, body: ByteArray): Quote? {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        val pairs = root.path("pairs")
        if (!pairs.isArray) {
            return null
        }
        val candidate = pairs.mapNotNull { pair -> parseCandidate(instrumentCode, pair) }
            .maxWithOrNull(PAIR_PRIORITY)
            ?: return null
        return Quote(
            instrumentId = instrumentCode,
            last = Money.of(candidate.priceUsd, USD),
            changePercent = candidate.changePercent,
            timestamp = Instant.now(),
        )
    }

    private fun parseCandidate(instrumentCode: String, pair: JsonNode): PairCandidate? {
        val baseToken = pair.path("baseToken")
        val baseSymbol = baseToken.path("symbol").asString("")
        val baseAddress = baseToken.path("address").asString("")
        if (!DexScreenerSymbolFormat.matches(instrumentCode, baseSymbol, baseAddress)) {
            return null
        }
        val priceUsd = pair.path("priceUsd").asString("").toDoubleOrNull() ?: return null
        if (priceUsd <= 0.0) {
            return null
        }
        val liquidityUsd = pair.path("liquidity").path("usd").asDouble(0.0)
        if (liquidityUsd <= 0.0) {
            return null
        }
        return PairCandidate(
            priceUsd = priceUsd,
            changePercent = pair.path("priceChange").path("h24").asDouble(0.0),
            stableQuote = isStableQuote(pair.path("quoteToken").path("symbol").asString("")),
            liquidityUsd = liquidityUsd,
            volumeUsd = pair.path("volume").path("h24").asDouble(0.0),
        )
    }

    private fun isStableQuote(symbol: String): Boolean {
        return symbol.trim().uppercase() in STABLE_QUOTES
    }

    private data class PairCandidate(
        val priceUsd: Double,
        val changePercent: Double,
        val stableQuote: Boolean,
        val liquidityUsd: Double,
        val volumeUsd: Double,
    )

    companion object {
        private const val USD = "USD"
        private val STABLE_QUOTES = setOf(
            "USD",
            "USDC",
            "USDT",
            "DAI",
            "BUSD",
            "FDUSD",
            "FRAX",
            "TUSD",
            "USDE",
        )
        private val PAIR_PRIORITY = compareBy<PairCandidate>(
            { candidate -> candidate.stableQuote },
            { candidate -> candidate.liquidityUsd },
            { candidate -> candidate.volumeUsd },
        )
    }
}
