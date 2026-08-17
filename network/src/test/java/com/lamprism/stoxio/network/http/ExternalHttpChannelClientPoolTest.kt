package com.lamprism.stoxio.network.http

import org.apache.hc.client5.http.SystemDefaultDnsResolver
import org.apache.hc.client5.http.cookie.BasicCookieStore
import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class ExternalHttpChannelClientPoolTest {

    @Test
    fun `client pool caches request factories by request mode`() {
        val clientPool = ExternalHttpChannelClientPool(
            ExternalHttpChannelSpec.direct(),
            FakeCookieStoreProvider(),
            SystemDefaultDnsResolver.INSTANCE,
        )

        val standard = clientPool.requestFactory(ChannelRequestMode.STANDARD)
        assertSame(
            standard,
            clientPool.requestFactory(ChannelRequestMode.STANDARD),
        )
        assertNotSame(
            standard,
            clientPool.requestFactory(ChannelRequestMode.NO_REDIRECTS),
        )
        clientPool.close()
    }

    private class FakeCookieStoreProvider : ExternalHttpCookieStoreProvider {

        private val cookieStore = BasicCookieStore()

        override fun cookieStore(channelId: String): BasicCookieStore {
            return cookieStore
        }

        override fun removeCookies(channelId: String, host: String) {
        }
    }
}
