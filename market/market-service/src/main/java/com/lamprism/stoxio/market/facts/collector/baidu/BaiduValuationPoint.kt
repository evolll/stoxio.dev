package com.lamprism.stoxio.market.facts.collector.baidu

import java.math.BigDecimal
import java.time.LocalDate

/**
 * One dated valuation chart point returned by Baidu.
 *
 * @author RollW
 */
data class BaiduValuationPoint(
    val date: LocalDate,
    val value: BigDecimal,
)
