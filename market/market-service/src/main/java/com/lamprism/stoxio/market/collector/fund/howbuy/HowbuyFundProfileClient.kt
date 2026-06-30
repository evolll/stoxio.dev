package com.lamprism.stoxio.market.collector.fund.howbuy

/**
 * Fetches Howbuy fund trade profile metadata.
 *
 * @author RollW
 */
interface HowbuyFundProfileClient {
    fun getRateShow(code: String): String
}
