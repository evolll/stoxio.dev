package com.lamprism.stoxio.market.profile.collector.fund.sina

import com.lamprism.stoxio.network.health.SourceRequestContext

/**
 * Fetches Sina Finance fund profile pages.
 *
 * @author RollW
 */
interface SinaFundProfileClient {
    fun getProfilePage(code: String, context: SourceRequestContext? = null): String

    fun getDealRule(code: String, context: SourceRequestContext? = null): String
}
