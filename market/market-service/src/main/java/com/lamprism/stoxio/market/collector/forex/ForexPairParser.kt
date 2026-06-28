package com.lamprism.stoxio.market.collector.forex

import org.springframework.stereotype.Component

/**
 * Parses Stoxio currency instrument codes into upstream currency pair legs.
 *
 * @author RollW
 */
@Component
class ForexPairParser {

    fun parse(code: String): ForexPair? {
        val upper = code.trim().uppercase()
        if (upper.length < MIN_PAIR_LENGTH) {
            return null
        }
        val base = upper.take(BASE_LENGTH)
        val rawQuote = when {
            upper.endsWith(CNYC_SUFFIX) -> CNY
            upper.endsWith(CNH_SUFFIX) -> CNY
            else -> upper.substring(BASE_LENGTH)
        }
        val quote = normalizeQuote(rawQuote)
        if (base.length != BASE_LENGTH || quote.isBlank()) {
            return null
        }
        return ForexPair(base, quote)
    }

    private fun normalizeQuote(value: String): String {
        if (value == CNH_SUFFIX || value == CNYC_SUFFIX) {
            return CNY
        }
        return value
    }

    companion object {
        private const val BASE_LENGTH = 3
        private const val MIN_PAIR_LENGTH = 6
        private const val CNY = "CNY"
        private const val CNH_SUFFIX = "CNH"
        private const val CNYC_SUFFIX = "CNYC"
    }
}
