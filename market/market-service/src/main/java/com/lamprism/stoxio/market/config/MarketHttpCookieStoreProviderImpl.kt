package com.lamprism.stoxio.market.config

import java.util.concurrent.ConcurrentHashMap
import org.apache.hc.client5.http.cookie.BasicCookieStore
import org.springframework.stereotype.Component

/**
 * Default in-memory cookie store provider for market HTTP channels.
 *
 * @author RollW
 */
@Component
class MarketHttpCookieStoreProviderImpl : MarketHttpCookieStoreProvider {

    private val stores = ConcurrentHashMap<String, BasicCookieStore>()

    override fun cookieStore(channelId: String): BasicCookieStore {
        return stores.computeIfAbsent(channelId) { BasicCookieStore() }
    }
}
