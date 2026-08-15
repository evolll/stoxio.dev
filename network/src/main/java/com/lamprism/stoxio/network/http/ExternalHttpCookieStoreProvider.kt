package com.lamprism.stoxio.network.http

import org.apache.hc.client5.http.cookie.BasicCookieStore

/**
 * Provides the cookie store bound to an outbound HTTP channel.
 *
 * @author RollW
 */
interface ExternalHttpCookieStoreProvider {

    fun cookieStore(channelId: String): BasicCookieStore

    fun removeCookies(channelId: String, host: String)
}
