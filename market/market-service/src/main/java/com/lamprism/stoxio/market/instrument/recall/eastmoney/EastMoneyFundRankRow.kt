package com.lamprism.stoxio.market.instrument.recall.eastmoney

/**
 * Minimal EastMoney ranking row needed for bounded recommendation recall.
 *
 * @author RollW
 */
data class EastMoneyFundRankRow(
    val code: String,
    val name: String,
    val category: String? = null,
)
