package com.lamprism.stoxio.market.collector.fund.sina

/**
 * Fetches Sina Finance fund profile pages.
 *
 * @author RollW
 */
interface SinaFundProfileClient {
    fun getProfilePage(code: String): String

    fun getDealRule(code: String): String
}
