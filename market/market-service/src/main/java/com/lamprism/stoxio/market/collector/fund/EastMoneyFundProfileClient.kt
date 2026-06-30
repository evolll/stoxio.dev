package com.lamprism.stoxio.market.collector.fund

/**
 * Fetches EastMoney F10 fund profile pages.
 *
 * @author RollW
 */
interface EastMoneyFundProfileClient {
    fun getFeePage(code: String): String
}
