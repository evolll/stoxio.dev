package com.lamprism.stoxio.market.upstream.eastmoney.futures

/**
 * Resolves a Chinese futures contract to its EastMoney market id by the product letters in the
 * contract code (for example "RB2510" -> product "RB" -> Shanghai Futures Exchange).
 *
 * EastMoney addresses a futures contract by the secid "{marketId}.{contract}". The product-to-market
 * mapping is static reference data for the mainstream products across the six domestic exchanges,
 * translated from the exchange/product table behind AKShare's futures_hist_em. A plain helper, not a
 * Spring bean.
 *
 * Market ids: 113 Shanghai Futures Exchange (SHFE), 114 Dalian Commodity Exchange (DCE),
 * 115 Zhengzhou Commodity Exchange (CZCE), 8 China Financial Futures Exchange (CFFEX),
 * 142 Shanghai International Energy Exchange (INE), 225 Guangzhou Futures Exchange (GFEX).
 *
 * @author RollW
 */
object FuturesExchangeResolver {

    private const val SHFE = "113"
    private const val DCE = "114"
    private const val CZCE = "115"
    private const val CFFEX = "8"
    private const val INE = "142"
    private const val GFEX = "225"

    /**
     * Returns the EastMoney market id for the [contract] (for example "RB2510", "IF2506"), or null
     * when the leading product letters are not a known product.
     */
    fun marketOf(contract: String): String? {
        val product = leadingLetters(contract)
        if (product.isEmpty()) {
            return null
        }
        val digits = contract.substring(product.length)
        if (!looksLikeContractMonth(digits)) {
            return null
        }
        return MARKET_BY_PRODUCT[product.uppercase()]
    }

    private fun looksLikeContractMonth(digits: String): Boolean {
        if (digits.length != 4) {
            return false
        }
        return digits.all { it.isDigit() } && digits.substring(2).toIntOrNull() in 1..12
    }

    /**
     * Whether [contract] names a known futures product.
     */
    fun contains(contract: String): Boolean {
        return marketOf(contract) != null
    }

    /**
     * Extracts the leading alphabetic product code from a contract, dropping the trailing month
     * digits (for example "RB2510" -> "RB", "IF2506" -> "IF").
     */
    private fun leadingLetters(contract: String): String {
        return contract.takeWhile { character -> character.isLetter() }
    }

    private val MARKET_BY_PRODUCT: Map<String, String> = mapOf(
        // Shanghai Futures Exchange
        "CU" to SHFE, "AL" to SHFE, "ZN" to SHFE, "PB" to SHFE, "NI" to SHFE, "SN" to SHFE,
        "AU" to SHFE, "AG" to SHFE, "RB" to SHFE, "WR" to SHFE, "HC" to SHFE, "SS" to SHFE,
        "BU" to SHFE, "RU" to SHFE, "FU" to SHFE, "SP" to SHFE, "NR" to INE, "SC" to INE,
        "LU" to INE, "BC" to INE, "EC" to INE,
        // Dalian Commodity Exchange
        "A" to DCE, "B" to DCE, "C" to DCE, "CS" to DCE, "M" to DCE, "Y" to DCE, "P" to DCE,
        "FB" to DCE, "BB" to DCE, "JD" to DCE, "RR" to DCE, "L" to DCE, "V" to DCE, "PP" to DCE,
        "J" to DCE, "JM" to DCE, "I" to DCE, "EG" to DCE, "EB" to DCE, "PG" to DCE, "LH" to DCE,
        // Zhengzhou Commodity Exchange
        "SR" to CZCE, "CF" to CZCE, "CY" to CZCE, "ZC" to CZCE, "TA" to CZCE, "MA" to CZCE,
        "FG" to CZCE, "RM" to CZCE, "OI" to CZCE, "RS" to CZCE, "SF" to CZCE, "SM" to CZCE,
        "AP" to CZCE, "CJ" to CZCE, "UR" to CZCE, "SA" to CZCE, "PF" to CZCE, "PK" to CZCE,
        // China Financial Futures Exchange
        "IF" to CFFEX, "IC" to CFFEX, "IH" to CFFEX, "IM" to CFFEX, "TS" to CFFEX, "TF" to CFFEX,
        "T" to CFFEX, "TL" to CFFEX,
        // Guangzhou Futures Exchange
        "SI" to GFEX, "LC" to GFEX,
    )
}
