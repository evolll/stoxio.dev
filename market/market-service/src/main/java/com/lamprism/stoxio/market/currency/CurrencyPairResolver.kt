package com.lamprism.stoxio.market.currency

import com.lamprism.stoxio.market.forex.collector.ForexMarketMap

/**
 * Resolves a forex pair code for a pair of display currencies.
 *
 * Display currencies use the ISO code (for example "CNY"), while the EastMoney forex feed quotes
 * the Chinese yuan as the offshore "CNH" pair. This mapping is applied so a "USD to CNY" request
 * resolves to the tradeable "USDCNH" pair. A plain helper rather than a bean: pure string routing
 * over reference data.
 *
 * @author RollW
 */
object CurrencyPairResolver {

    private const val CNY = "CNY"
    private const val CNH = "CNH"

    /**
     * Returns the forex pair code that prices one unit of [base] in [quote] together with whether
     * the stored rate must be inverted, or null when no direct pair exists.
     *
     * For example ("USD", "CNY") resolves to "USDCNH" with invert=false, while ("CNY", "USD")
     * resolves to "USDCNH" with invert=true.
     */
    fun directPair(base: String, quote: String): ForexPair? {
        val baseLeg = toForexLeg(base)
        val quoteLeg = toForexLeg(quote)
        val forward = "$baseLeg$quoteLeg"
        if (ForexMarketMap.contains(forward)) {
            return ForexPair(forward, false)
        }
        val backward = "$quoteLeg$baseLeg"
        if (ForexMarketMap.contains(backward)) {
            return ForexPair(backward, true)
        }
        return null
    }

    /**
     * Maps a display currency to the forex feed's leg symbol, translating CNY to the offshore CNH.
     */
    private fun toForexLeg(currency: String): String {
        val upper = currency.uppercase()
        if (upper == CNY) {
            return CNH
        }
        return upper
    }

    /**
     * A resolved forex pair: the feed [code] and whether its stored rate must be inverted to express
     * the requested direction.
     */
    data class ForexPair(
        val code: String,
        val invert: Boolean,
    )
}
