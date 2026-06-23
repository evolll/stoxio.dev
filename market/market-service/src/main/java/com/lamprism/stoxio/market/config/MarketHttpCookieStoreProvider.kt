package com.lamprism.stoxio.market.config

import org.apache.hc.client5.http.cookie.BasicCookieStore

/**
 * Provides the cookie store bound to an outbound market HTTP channel.
 *
 * @author RollW
 */
interface MarketHttpCookieStoreProvider {

    fun cookieStore(channelId: String): BasicCookieStore
}
