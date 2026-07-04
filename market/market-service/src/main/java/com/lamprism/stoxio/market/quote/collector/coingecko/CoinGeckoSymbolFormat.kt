package com.lamprism.stoxio.market.quote.collector.coingecko

/**
 * Maps common crypto symbols to CoinGecko coin ids.
 *
 * @author RollW
 */
object CoinGeckoSymbolFormat {

    fun coinId(code: String): String {
        val normalized = code.trim().uppercase().substringBefore("-")
        return COIN_IDS[normalized] ?: normalized.lowercase()
    }

    private val COIN_IDS = mapOf(
        "BTC" to "bitcoin",
        "ETH" to "ethereum",
        "BNB" to "binancecoin",
        "SOL" to "solana",
        "XRP" to "ripple",
        "ADA" to "cardano",
        "DOGE" to "dogecoin",
        "TRX" to "tron",
        "AVAX" to "avalanche-2",
        "DOT" to "polkadot",
    )
}
