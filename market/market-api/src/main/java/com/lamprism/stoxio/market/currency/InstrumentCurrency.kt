package com.lamprism.stoxio.market.currency

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * Resolves the trading currency of an instrument from its type and region.
 *
 * With region as a first-class dimension the rule is direct: the region names the market, so a HK
 * instrument is HKD, a US instrument USD, a CN instrument CNY. Crypto is quoted in USD. This replaces
 * the former bug where every index was forced to CNY, and the later workaround that guessed an
 * index's market from whether its code contained a letter; region answers that exactly now.
 *
 * Lives in market-api so the [Instrument] domain model can expose currency as a computed property
 * without a database column, while remaining the single source of truth shared by every collector.
 *
 * @author RollW
 */
object InstrumentCurrency {

    /**
     * The ISO 4217 currency an instrument of [type] in [region] trades in.
     */
    @JvmStatic
    fun of(type: InstrumentType, region: Region): String {
        if (type == InstrumentType.CRYPTO) {
            return USD
        }
        return when (region) {
            Region.CN -> CNY
            Region.US -> USD
            Region.HK -> HKD
            Region.GLOBAL -> USD
        }
    }

    private const val CNY = "CNY"
    private const val USD = "USD"
    private const val HKD = "HKD"
}
