package com.lamprism.stoxio.market.collector.fund

import java.time.LocalDate

/**
 * The raw NAV figures parsed from the EastMoney fund estimate payload, before they are shaped into a
 * domain valuation. [dwjz] is the last published unit net value, [gsz] EastMoney's intraday estimate
 * and [gszzl] its estimated change percent; [navDate] is the publish date of [dwjz].
 *
 * @author RollW
 */
data class FundNavSnapshot(
    val name: String,
    val dwjz: Double,
    val gsz: Double?,
    val gszzl: Double?,
    val navDate: LocalDate?,
)
