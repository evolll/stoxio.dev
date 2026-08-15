package com.lamprism.stoxio.network.http

import java.util.concurrent.ConcurrentHashMap
import org.apache.hc.client5.http.cookie.BasicCookieStore
import org.springframework.stereotype.Component

/**
 * Default in-memory cookie store provider for outbound HTTP channels.
 *
 * @author RollW
 */
@Component
class ExternalHttpCookieStoreProviderImpl : ExternalHttpCookieStoreProvider {

    private val stores = ConcurrentHashMap<String, BasicCookieStore>()

    override fun cookieStore(channelId: String): BasicCookieStore {
        return stores.computeIfAbsent(channelId) { BasicCookieStore() }
    }

    override fun removeCookies(channelId: String, host: String) {
        stores.computeIfPresent(channelId) { _, store ->
            val remaining = BasicCookieStore()
            for (cookie in store.cookies) {
                if (!matchesHost(cookie.domain, host)) {
                    remaining.addCookie(cookie)
                }
            }
            remaining
        }
    }

    private fun matchesHost(cookieDomain: String?, host: String): Boolean {
        if (cookieDomain == null) {
            return false
        }
        val normalized = cookieDomain.trimStart('.')
        return normalized.equals(host, ignoreCase = true) ||
                host.endsWith(".$normalized", ignoreCase = true)
    }
}
