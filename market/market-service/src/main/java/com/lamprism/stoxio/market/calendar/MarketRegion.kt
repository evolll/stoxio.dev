package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.InstrumentType

/**
 * The trading-session region an instrument belongs to. The mainland China exchanges share one
 * published holiday calendar; the US and Hong Kong markets each have their own sessions inferred
 * from a representative index. Instrument types that are not exchange-traded sessions (currency,
 * crypto, global futures) are treated as continuous and never blocked as non-trading days.
 *
 * @author RollW
 */
enum class MarketRegion {
    CN,
    US,
    HK,
    CONTINUOUS,
    ;

    companion object {

        /**
         * Maps an [InstrumentType] to its trading region. Mainland-listed funds, ETFs, bonds and
         * A-share indices follow the China calendar; US and HK stocks follow their own.
         */
        @JvmStatic
        fun of(type: InstrumentType): MarketRegion {
            return when (type) {
                InstrumentType.STOCK_CN,
                InstrumentType.FUND,
                InstrumentType.ETF,
                InstrumentType.INDEX,
                InstrumentType.BOND,
                InstrumentType.FUTURES -> CN
                InstrumentType.STOCK_US -> US
                InstrumentType.STOCK_HK -> HK
                InstrumentType.CURRENCY,
                InstrumentType.CRYPTO,
                InstrumentType.FUTURES_GLOBAL -> CONTINUOUS
            }
        }
    }
}
