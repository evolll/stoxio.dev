package com.lamprism.stoxio.market.profile.collector.fund.howbuy

import com.lamprism.stoxio.network.health.SourceRequestContext

/**
 * Fetches Howbuy fund trade profile metadata.
 *
 * @author RollW
 */
interface HowbuyFundProfileClient {
    fun getRateShow(code: String, context: SourceRequestContext? = null): String
}
