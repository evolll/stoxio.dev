package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The trading-session region an instrument belongs to. The mainland China exchanges share one
 * published holiday calendar; the US and Hong Kong markets each have their own sessions inferred
 * from a representative index. Instruments that are not exchange-traded sessions (currency, crypto,
 * global futures — all [Region.GLOBAL]) are treated as continuous and never blocked as non-trading
 * days.
 *
 * @author RollW
 */
enum class MarketRegion(
    /**
     * The wall-clock zone of this region, used to decide which calendar day a UTC instant belongs to.
     * Continuous (24h) markets have no local session, so UTC is used.
     */
    val zoneId: ZoneId,
) {
    CN(ZoneId.of("Asia/Shanghai")),
    US(ZoneId.of("America/New_York")),
    HK(ZoneId.of("Asia/Hong_Kong")),
    CONTINUOUS(ZoneId.of("UTC")),
    ;

    companion object {

        /**
         * Maps a [Region] to its trading-session calendar. CN/US/HK each follow their own exchange
         * sessions; [Region.GLOBAL] (forex, crypto, international futures) trades continuously.
         */
        @JvmStatic
        fun of(region: Region): MarketRegion {
            return when (region) {
                Region.CN -> CN
                Region.US -> US
                Region.HK -> HK
                Region.GLOBAL -> CONTINUOUS
            }
        }

        /**
         * The calendar day [instant] falls on in the market zone of [region]. Used to stamp a quote's
         * session trade date so "one row per code per trading day" is decided in the market's own
         * time, not the server's default zone.
         */
        @JvmStatic
        fun tradeDateOf(region: Region, instant: Instant): LocalDate =
            instant.atZone(of(region).zoneId).toLocalDate()
    }
}
