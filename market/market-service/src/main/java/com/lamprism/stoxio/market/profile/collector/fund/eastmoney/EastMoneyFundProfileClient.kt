package com.lamprism.stoxio.market.profile.collector.fund.eastmoney

import com.lamprism.stoxio.network.health.SourceRequestContext

/**
 * Fetches EastMoney F10 fund profile pages.
 *
 * @author RollW
 */
interface EastMoneyFundProfileClient {
    fun getFeePage(code: String, context: SourceRequestContext? = null): String
}
