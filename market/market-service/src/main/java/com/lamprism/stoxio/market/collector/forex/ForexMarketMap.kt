package com.lamprism.stoxio.market.collector.forex

/**
 * Maps an EastMoney forex symbol (for example "USDCNH") to its market prefix.
 *
 * Translated from AKShare's akshare/forex/cons.py symbol_market_map. The prefix is prepended to the
 * symbol to form the push2 secid, for example "133.USDCNH". Three markets appear:
 *
 *  - 119: international cross rates
 *  - 120: CNY reference rates (codes ending in "C")
 *  - 133: offshore CNH pairs
 *
 * This is plain reference data, not a Spring bean.
 *
 * @author RollW
 */
object ForexMarketMap {

    /**
     * Returns the market prefix for [symbol], or null when the symbol is not a known forex pair.
     */
    fun prefixOf(symbol: String): String? {
        return MARKET_BY_SYMBOL[symbol.uppercase()]
    }

    /**
     * Whether [symbol] is a known forex pair.
     */
    fun contains(symbol: String): Boolean {
        return MARKET_BY_SYMBOL.containsKey(symbol.uppercase())
    }

    /**
     * All known forex pair symbols.
     */
    fun symbols(): Set<String> {
        return MARKET_BY_SYMBOL.keys
    }

    private val MARKET_BY_SYMBOL: Map<String, String> = mapOf(
        "EURCNYC" to "120", "JPYZAR" to "119", "NZDCNYC" to "120", "CNYRUBC" to "120",
        "AUDCNYC" to "120", "JPYGBP" to "119", "JPYSGD" to "119", "JPYCNH" to "133",
        "JPYAUD" to "119", "USDBRL" to "119", "JPYEUR" to "119", "JPYTRY" to "119",
        "JPYCAD" to "119", "CHFZAR" to "119", "JPYHKD" to "119", "SEKEUR" to "119",
        "JPYUSD" to "119", "GBPCNYC" to "120", "JPYNZD" to "119", "CHFGBP" to "119",
        "USDIDR" to "119", "CHFSGD" to "119", "USDPLN" to "119", "CHFCNH" to "133",
        "SEKUSD" to "119", "CHFAUD" to "119", "USDKRW" to "119", "EURPLN" to "119",
        "USDHUF" to "119", "CHFCAD" to "119", "USDTHB" to "119", "CHFEUR" to "119",
        "JPYCNYC" to "120", "EURHUF" to "119", "CHFHKD" to "119", "SGDCNYC" to "120",
        "CHFUSD" to "119", "USDINR" to "119", "USDCZK" to "119", "CHFNZD" to "119",
        "USDMXN" to "119", "GBPPLN" to "119", "USDZAR" to "119", "JPYCHF" to "119",
        "EURCZK" to "119", "EURZAR" to "119", "CADCNYC" to "120", "NOKEUR" to "119",
        "NZDGBP" to "119", "NOKUSD" to "119", "NZDSGD" to "119", "USDGBP" to "119",
        "HKDGBP" to "119", "NZDCNH" to "133", "NZDAUD" to "119", "HKDSGD" to "119",
        "CNYSARC" to "120", "USDSGD" to "119", "CNYAEDC" to "120", "EURGBP" to "119",
        "CADGBP" to "119", "USDCNH" to "133", "CNYTRYC" to "120", "CADSGD" to "119",
        "USDAUD" to "119", "GBPZAR" to "119", "EURSGD" to "119", "HKDCNH" to "133",
        "NZDCAD" to "119", "CADCNH" to "133", "HKDAUD" to "119", "NZDEUR" to "119",
        "EURCNH" to "133", "EURAUD" to "119", "NZDHKD" to "119", "CADAUD" to "119",
        "AUDGBP" to "119", "USDDKK" to "119", "HKDCAD" to "119", "USDCAD" to "119",
        "AUDSGD" to "119", "USDTRY" to "119", "EURTRY" to "119", "USDEUR" to "119",
        "NZDUSD" to "119", "SGDGBP" to "119", "USDHKD" to "119", "AUDCNH" to "133",
        "EURDKK" to "119", "USDARS" to "119", "USDSAR" to "119", "TRYUSD" to "119",
        "TRYEUR" to "119", "SARUSD" to "119", "INRUSD" to "119", "HUFUSD" to "119",
        "HUFEUR" to "119", "HKDUSD" to "119", "HKDEUR" to "119", "HKDCNYC" to "120",
        "EURCAD" to "119", "DKKUSD" to "119", "DKKEUR" to "119", "CNYMOPC" to "120",
        "CNHSGD" to "133", "CNHGBP" to "133", "CNHAUD" to "133", "CADEUR" to "119",
        "SGDCNH" to "133", "EURHKD" to "119", "CADHKD" to "119", "USDCNYC" to "120",
        "GBPSGD" to "119", "EURUSD" to "119", "SGDAUD" to "119", "HKDNZD" to "119",
        "USDNZD" to "119", "GBPCNH" to "133", "CADUSD" to "119", "AUDCAD" to "119",
        "CNYTHBC" to "120", "CNHEUR" to "133", "GBPAUD" to "119", "AUDEUR" to "119",
        "CADNZD" to "119", "EURNZD" to "119", "CNHCAD" to "133", "AUDHKD" to "119",
        "SGDCAD" to "119", "AUDUSD" to "119", "SGDEUR" to "119", "CNHHKD" to "133",
        "GBPCAD" to "119", "CNHUSD" to "133", "SGDHKD" to "119", "GBPEUR" to "119",
        "SGDUSD" to "119", "AUDNZD" to "119", "GBPHKD" to "119", "GBPUSD" to "119",
        "CNHNZD" to "133", "CHFCNYC" to "120", "SGDNZD" to "119", "ZARGBP" to "119",
        "USDNOK" to "119", "GBPNZD" to "119", "CZKEUR" to "119", "EURNOK" to "119",
        "CHFJPY" to "119", "NZDCHF" to "119", "PLNGBP" to "119", "HKDCHF" to "119",
        "ZARUSD" to "119", "USDCHF" to "119", "ZAREUR" to "119", "MXNUSD" to "119",
        "EURCHF" to "119", "CADCHF" to "119", "CZKUSD" to "119", "CNYKRWC" to "120",
        "CNHCHF" to "133", "AUDCHF" to "119", "PLNEUR" to "119", "CNYMXNC" to "120",
        "SGDCHF" to "119", "PLNUSD" to "119", "USDSEK" to "119", "GBPCHF" to "119",
        "EURSEK" to "119", "CNYMYRC" to "120", "NZDJPY" to "119", "ZARCHF" to "119",
        "USDJPY" to "119", "THBUSD" to "119", "HKDJPY" to "119", "EURJPY" to "119",
        "CADJPY" to "119", "AUDJPY" to "119", "TRYJPY" to "119", "CNHJPY" to "133",
        "SGDJPY" to "119", "GBPJPY" to "119", "CNYZARC" to "120", "ZARJPY" to "119",
        "USDRUB" to "119", "CNYDKKC" to "120", "CNYNOKC" to "120", "CNYHUFC" to "120",
        "CNYPLNC" to "120", "CNYSEKC" to "120",
    )
}
