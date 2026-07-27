package com.lamprism.stoxio.market.quote.collector.dexscreener

/**
 * Normalizes a crypto instrument code for DEX Screener pair search.
 *
 * @author RollW
 */
object DexScreenerSymbolFormat {

    fun query(code: String): String {
        return code.trim()
            .substringBefore('-')
            .substringBefore('/')
            .trim()
    }

    fun matches(
        targetCode: String,
        tokenSymbol: String,
        tokenAddress: String,
    ): Boolean {
        val target = query(targetCode)
        if (target.isBlank()) {
            return false
        }
        if (tokenAddress.equals(target, ignoreCase = true)) {
            return true
        }
        val normalizedToken = tokenSymbol.trim().uppercase()
        if (normalizedToken == target.uppercase()) {
            return true
        }
        return WRAPPED_SYMBOLS[target.uppercase()]?.contains(normalizedToken) == true
    }

    private val WRAPPED_SYMBOLS = mapOf(
        "BTC" to setOf("BTC", "WBTC"),
        "ETH" to setOf("ETH", "WETH"),
        "BNB" to setOf("BNB", "WBNB"),
        "SOL" to setOf("SOL", "WSOL"),
        "MATIC" to setOf("MATIC", "WMATIC", "POL", "WPOL"),
        "AVAX" to setOf("AVAX", "WAVAX"),
    )
}
