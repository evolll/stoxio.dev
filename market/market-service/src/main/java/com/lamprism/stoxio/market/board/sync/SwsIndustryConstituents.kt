package com.lamprism.stoxio.market.board.sync

/**
 * Source rows for one Shenwan 2021 first-level industry.
 *
 * @author RollW
 */
data class SwsIndustryConstituents(
    val industryCode: String,
    val stockCodes: Set<String>,
)
