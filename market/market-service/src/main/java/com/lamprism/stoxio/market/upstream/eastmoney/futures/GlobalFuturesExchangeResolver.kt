package com.lamprism.stoxio.market.upstream.eastmoney.futures

/**
 * Resolves an international futures contract to its EastMoney global market id by the product letters
 * in the contract code (for example "HG00Y" -> product "HG" -> metals market 101).
 *
 * EastMoney addresses an international futures contract by the secid "{marketId}.{contract}" on the
 * same push2his endpoint as domestic instruments. The product-to-market rules are translated from
 * AKShare's futures_hf_em (futures_global_hist_em). A plain helper, not a Spring bean.
 *
 * Market ids: 101 metals and precious metals, 102 energy, 103 agriculture and financials,
 * 104 China-specific, 108 soft commodities, 109 LME-style L-prefixed, 110 MPM, 111 Japan (J-prefix),
 * 112 single-letter products.
 *
 * @author RollW
 */
object GlobalFuturesExchangeResolver {

    private const val METALS = "101"
    private const val ENERGY = "102"
    private const val AGRI_FINANCIAL = "103"
    private const val CHINA_SPECIFIC = "104"
    private const val SOFT = "108"
    private const val LME_STYLE = "109"
    private const val MPM = "110"
    private const val JAPAN = "111"
    private const val SINGLE_LETTER = "112"

    /**
     * Returns the EastMoney global market id for the [contract], or null when the product is not a
     * known international product.
     */
    fun marketOf(contract: String): String? {
        val product = leadingLetters(contract).uppercase()
        if (product.isEmpty()) {
            return null
        }
        MARKET_BY_PRODUCT[product]?.let { market ->
            return market
        }
        if (product in LME_PRODUCTS) {
            return LME_STYLE
        }
        if (product == "MPM") {
            return MPM
        }
        if (product.startsWith("J")) {
            return JAPAN
        }
        if (product in SINGLE_LETTER_PRODUCTS) {
            return SINGLE_LETTER
        }
        return null
    }

    /**
     * Whether [contract] names a known international futures product.
     */
    fun contains(contract: String): Boolean {
        return marketOf(contract) != null
    }

    private fun leadingLetters(contract: String): String {
        return contract.takeWhile { character -> character.isLetter() }
    }

    private val MARKET_BY_PRODUCT: Map<String, String> = buildMap {
        listOf("HG", "GC", "SI", "QI", "QO", "MGC", "LTH").forEach { put(it, METALS) }
        listOf("CL", "NG", "RB", "HO", "PA", "PL", "QM").forEach { put(it, ENERGY) }
        listOf(
            "ZW", "ZM", "ZS", "ZC", "XC", "XK", "XW", "YM", "TY", "US", "EH", "ZL", "ZR", "ZO",
            "FV", "TU", "UL", "NQ", "ES",
        ).forEach { put(it, AGRI_FINANCIAL) }
        listOf("TF", "RT", "CN").forEach { put(it, CHINA_SPECIFIC) }
        listOf("SB", "CT", "SF").forEach { put(it, SOFT) }
    }

    private val LME_PRODUCTS = setOf("LCPT", "LZNT", "LALT", "LTNT", "LLDT", "LNKT")

    private val SINGLE_LETTER_PRODUCTS = setOf("M", "B", "G")
}
