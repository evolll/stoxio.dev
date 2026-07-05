package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import java.util.concurrent.ConcurrentHashMap
import org.apache.hc.client5.http.auth.AuthScope
import org.apache.hc.client5.http.config.RequestConfig
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactoryBuilder
import org.apache.hc.client5.http.ssl.TrustAllStrategy
import org.apache.hc.core5.http.io.SocketConfig
import org.apache.hc.core5.ssl.SSLContexts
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

    fun isInsecureTlsHost(host: String?): Boolean {
        val normalizedHost = host?.trim()?.lowercase() ?: return false
        if (normalizedHost.isEmpty()) {
            return false
        }
        val hosts = insecureTlsHosts()
        return hosts.contains(MarketHttpConfigKeys.INSECURE_TLS_ALL_HOSTS) || hosts.contains(normalizedHost)
    }

    override fun destroy() {
        for (channel in channels.values) {
            runCatching { channel.requestFactory.destroy() }
            runCatching { channel.noRedirectRequestFactory.destroy() }
            runCatching { channel.insecureRequestFactory.destroy() }
            runCatching { channel.insecureNoRedirectRequestFactory.destroy() }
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
        val insecureRequestFactory = HttpComponentsClientHttpRequestFactory(
            buildHttpClient(spec, redirectsEnabled = true, insecureTls = true)
        )
        val insecureNoRedirectRequestFactory = HttpComponentsClientHttpRequestFactory(
            buildHttpClient(spec, redirectsEnabled = false, insecureTls = true)
        )
        return MarketHttpChannel(
            spec,
            requestFactory,
            noRedirectRequestFactory,
            insecureRequestFactory,
            insecureNoRedirectRequestFactory,
        )
    }

    private fun buildHttpClient(
        spec: MarketHttpChannelSpec,
        redirectsEnabled: Boolean,
        insecureTls: Boolean = false,
    ) = HttpClients.custom()
        .setConnectionManager(buildConnectionManager(spec, insecureTls))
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

    @Suppress("DEPRECATION")
    private fun buildConnectionManager(
        spec: MarketHttpChannelSpec,
        insecureTls: Boolean,
    ) = PoolingHttpClientConnectionManagerBuilder.create()
        .apply {
            if (insecureTls) {
                setSSLSocketFactory(insecureSslSocketFactory())
            }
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

    private fun insecureTlsHosts(): Set<String> {
        val configured = configProvider[
            MarketHttpConfigKeys.INSECURE_TLS_HOSTS,
            MarketHttpConfigKeys.DEFAULT_INSECURE_TLS_HOSTS,
        ]
        val hosts = LinkedHashSet<String>()
        for (entryGroup in configured) {
            for (entry in entryGroup.split(',')) {
                val host = entry.trim().lowercase()
                if (host.isNotEmpty()) {
                    hosts.add(host)
                }
            }
        }
        return hosts
    }

    private fun insecureSslSocketFactory() = SSLConnectionSocketFactoryBuilder.create()
        .setSslContext(
            SSLContexts.custom()
                .loadTrustMaterial(null, TrustAllStrategy.INSTANCE)
                .build()
        )
        .setHostnameVerifier(NoopHostnameVerifier.INSTANCE)
        .build()

    companion object {
        private val logger = LoggerFactory.getLogger(MarketHttpChannelRegistry::class.java)
    }
}
