package com.lamprism.stoxio.market.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.futures.FuturesExchangeResolver
import com.lamprism.stoxio.market.collector.futures.GlobalFuturesExchangeResolver

/**
 * Builds the EastMoney push2 secid ("market.code") for an instrument.
 *
 * The market prefix is determined by the instrument's region and type and, for the on-exchange
 * Chinese types, by the code itself. US listings have no deterministic prefix, so they are resolved
 * through the discovery API via [ExchangeResolver] (which caches results) — this is true for every US
 * asset class (stock, ETF, bond), which region now distinguishes directly rather than guessing from
 * whether the code contains a letter.
 *
 * This routing was previously duplicated across one collector per instrument type. Centralizing it
 * lets a single provider collector serve every EastMoney-backed type. It is a plain helper held by
 * the collector rather than a Spring bean, since it is an internal detail of the EastMoney source.
 *
 * @author RollW
 */
class SecidResolver(
    private val exchangeResolver: ExchangeResolver,
) {

    /**
     * Returns the push2 secid for [id], for example "1.600519", "0.000001", "116.00700" or
     * "105.AAPL".
     *
     * @param id the instrument identifier
     * @return the composite secid used by the push2 and push2his endpoints
     */
    fun resolve(id: InstrumentId): String {
        val code = id.code
        // A US listing of any asset class (stock, ETF, bond) has no deterministic prefix, so it is
        // resolved through the discovery API by its real QuoteID. Region answers "is this US" directly.
        if (id.region == Region.US) {
            return exchangeResolver.resolveSecid(code.uppercase())
        }
        return when (id.type) {
            InstrumentType.STOCK -> stockSecid(id)

            InstrumentType.INDEX -> indexSecid(code)

            InstrumentType.BOND,
            InstrumentType.FUND,
            InstrumentType.ETF -> "${chineseStockPrefix(code)}.$code"

            InstrumentType.FUTURES -> futuresSecid(id, code)

            else -> exchangeResolver.resolveSecid(code.uppercase())
        }
    }

    /**
     * Secid for a stock by region: Hong Kong takes the fixed HK prefix, mainland takes the
     * Shanghai/Shenzhen prefix from the code. (US was already handled in [resolve].)
     */
    private fun stockSecid(id: InstrumentId): String {
        val code = id.code
        return when (id.region) {
            Region.HK -> "${EastMoneyConstants.HONG_KONG_PREFIX}.$code"
            else -> "${chineseStockPrefix(code)}.$code"
        }
    }

    /**
     * Secid for a futures contract. A domestic exchange prefix is resolved from the product code;
     * an international contract (region GLOBAL) and anything unmapped falls back to the discovery API.
     */
    private fun futuresSecid(id: InstrumentId, code: String): String {
        val market = if (id.region == Region.GLOBAL) {
            GlobalFuturesExchangeResolver.marketOf(code)
        } else {
            FuturesExchangeResolver.marketOf(code)
        }
        return if (market != null) {
            "$market.${code.uppercase()}"
        } else {
            exchangeResolver.resolveSecid(code.uppercase())
        }
    }

    /**
     * Determines whether a code belongs to Shanghai (prefix "1") or Shenzhen (prefix "0").
     *
     * Shanghai: 6xx (main board), 9xx (B shares), 5xx (ETF/warrants),
     * 01x-02x (treasury/local gov bonds), 10x-14x (corporate/convertible bonds), 20x (repos).
     *
     * Shenzhen: 00x (main board), 002/003 (SME), 3xx (ChiNext), 12x (SZ convertible bonds).
     */
    private fun chineseStockPrefix(code: String): String {
        val first = code.firstOrNull() ?: return EastMoneyConstants.SHENZHEN_PREFIX
        if (first == '6' || first == '9' || first == '5') {
            return EastMoneyConstants.SHANGHAI_PREFIX
        }
        if (first == '0') {
            val second = code.getOrNull(1)
            if (second == '1' || second == '2') {
                return EastMoneyConstants.SHANGHAI_PREFIX
            }
            return EastMoneyConstants.SHENZHEN_PREFIX
        }
        if (first == '1') {
            val second = code.getOrNull(1)
            if (second == '0' || second == '1' || second == '2' || second == '3' || second == '4') {
                return EastMoneyConstants.SHANGHAI_PREFIX
            }
            return EastMoneyConstants.SHENZHEN_PREFIX
        }
        if (first == '2') {
            val second = code.getOrNull(1)
            if (second == '0') {
                return EastMoneyConstants.SHANGHAI_PREFIX
            }
            return EastMoneyConstants.SHENZHEN_PREFIX
        }
        return EastMoneyConstants.SHENZHEN_PREFIX
    }

    /**
     * Resolves an index secid. A domestic A-share index (region CN) follows the 000/880 (Shanghai)
     * versus 399 (Shenzhen) ranges. An overseas index (for example HSI, NDX, SPX) has no deterministic
     * prefix, so it is resolved through the discovery API, which returns the right QuoteID such as
     * "100.HSI".
     */
    private fun indexSecid(code: String): String {
        if (code.any { character -> character.isLetter() }) {
            return exchangeResolver.resolveSecid(code.uppercase(), preferIndex = true)
        }
        val prefix = if (code.startsWith("000") || code.startsWith("880")) {
            EastMoneyConstants.SHANGHAI_PREFIX
        } else {
            EastMoneyConstants.SHENZHEN_PREFIX
        }
        return "$prefix.$code"
    }
}
