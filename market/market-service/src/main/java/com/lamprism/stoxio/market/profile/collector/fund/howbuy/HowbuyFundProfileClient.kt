package com.lamprism.stoxio.market.profile.collector.fund.howbuy

/**
 * Fetches Howbuy fund trade profile metadata.
 *
 * @author RollW
 */
interface HowbuyFundProfileClient {
    fun getRateShow(code: String): String
}
