package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import java.time.Instant

/**
 * CNINFO fund announcement metadata used by profile history collectors.
 *
 * @author RollW
 */
data class CninfoFundAnnouncement(
    val secCode: String,
    val title: String,
    val adjunctUrl: String,
    val publishedAt: Instant,
)
