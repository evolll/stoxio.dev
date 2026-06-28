package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import java.util.concurrent.ConcurrentHashMap
import org.apache.hc.client5.http.auth.AuthScope
import org.apache.hc.client5.http.config.RequestConfig
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.core5.http.io.SocketConfig
import org.apache.hc.core5.util.Timeout
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory
import org.springframework.stereotype.Component

/**
 * Builds and selects outbound HTTP channels from runtime configuration.
 *
 * @author RollW
 */
@Component
class MarketHttpChannelRegistry(
    private val configProvider: ConfigProvider,
    private val cookieStoreProvider: MarketHttpCookieStoreProvider,
    private val channelInitializers: List<MarketHttpChannelInitializer>,
) : DisposableBean {

    private val channels = ConcurrentHashMap<String, MarketHttpChannel>()

    fun select(): MarketHttpChannel {
        return select(null)
    }

    fun select(channelId: String?): MarketHttpChannel {
        if (channelId != null) {
            return channelById(channelId)
        }

        val specs = MarketHttpChannelSpec.configured(configProvider)
        val candidates = specs.map { channel(it) }
        return selectBest(candidates)
    }

    fun direct(): MarketHttpChannel {
        return channel(MarketHttpChannelSpec.direct())
    }

    fun fallbackToDirect(): Boolean {
        return configProvider[MarketHttpConfigKeys.PROXY_FALLBACK_TO_DIRECT, MarketHttpConfigKeys.DEFAULT_PROXY_FALLBACK_TO_DIRECT]
    }

    override fun destroy() {
        for (channel in channels.values) {
            runCatching { channel.requestFactory.destroy() }
            runCatching { channel.noRedirectRequestFactory.destroy() }
        }
        channels.clear()
    }

    private fun channelById(id: String): MarketHttpChannel {
        val configured = MarketHttpChannelSpec.configured(configProvider)
            .firstOrNull { it.id == id }
        if (configured != null) {
            return channel(configured)
        }
        if (id == MarketHttpChannelSpec.DIRECT_ID) {
            return direct()
        }
        logger.warn("Forced market HTTP channel '{}' is no longer configured; using direct channel", id)
        return direct()
    }

    private fun channel(spec: MarketHttpChannelSpec): MarketHttpChannel {
        return channels.computeIfAbsent(spec.id) { buildChannel(spec) }
    }

    private fun selectBest(candidates: List<MarketHttpChannel>): MarketHttpChannel {
        val now = System.currentTimeMillis()
        val available = candidates.filter { it.isAvailable(now) }
        val pool = available.ifEmpty {
            if (fallbackToDirect()) {
                return direct()
            }
            candidates
        }
        return pool.minBy { it.score(now) }
    }

    private fun buildChannel(spec: MarketHttpChannelSpec): MarketHttpChannel {
        for (initializer in channelInitializers) {
            initializer.initialize(spec.id)
        }
        val requestFactory = HttpComponentsClientHttpRequestFactory(buildHttpClient(spec, redirectsEnabled = true))
        val noRedirectRequestFactory = HttpComponentsClientHttpRequestFactory(buildHttpClient(spec, redirectsEnabled = false))
        return MarketHttpChannel(spec, requestFactory, noRedirectRequestFactory)
    }

    private fun buildHttpClient(spec: MarketHttpChannelSpec, redirectsEnabled: Boolean) = HttpClients.custom()
        .setConnectionManager(buildConnectionManager(spec))
        .setDefaultCookieStore(cookieStoreProvider.cookieStore(spec.id))
        .setDefaultCredentialsProvider(buildCredentialsProvider(spec))
        .apply {
            val proxy = spec.proxy
            if (proxy != null && !proxy.isSocks) {
                setProxy(proxy.httpHost)
            }
        }
        .setDefaultRequestConfig(
            RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                .setResponseTimeout(Timeout.ofSeconds(30))
                .setRedirectsEnabled(redirectsEnabled)
                .build(),
        )
        .build()

    private fun buildConnectionManager(spec: MarketHttpChannelSpec) = PoolingHttpClientConnectionManagerBuilder.create()
        .apply {
            val proxy = spec.proxy
            if (proxy != null && proxy.isSocks) {
                setDefaultSocketConfig(
                    SocketConfig.custom()
                        .setSocksProxyAddress(proxy.socksAddress)
                        .build(),
                )
            }
        }
        .build()
        .apply {
            defaultMaxPerRoute = 10
            maxTotal = 50
        }

    private fun buildCredentialsProvider(spec: MarketHttpChannelSpec): BasicCredentialsProvider {
        val provider = BasicCredentialsProvider()
        val proxy = spec.proxy
        if (proxy != null && proxy.hasCredentials && !proxy.isSocks) {
            provider.setCredentials(AuthScope(proxy.hostName, proxy.port), proxy.credentials)
        }
        return provider
    }

    companion object {
        private val logger = LoggerFactory.getLogger(MarketHttpChannelRegistry::class.java)
    }
}
