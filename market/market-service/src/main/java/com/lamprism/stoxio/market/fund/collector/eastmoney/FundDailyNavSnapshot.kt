package com.lamprism.stoxio.market.fund.collector.eastmoney

import java.time.LocalDate

/**
 * Latest published fund NAV from the daily NAV table.
 *
 * @author RollW
 */
data class FundDailyNavSnapshot(
    val nav: Double,
    val changePercent: Double,
    val navDate: LocalDate,
)
