package com.lamprism.stoxio.market.profile.collector.fund.eastmoney

/**
 * Fetches EastMoney F10 fund profile pages.
 *
 * @author RollW
 */
interface EastMoneyFundProfileClient {
    fun getFeePage(code: String): String
}
