package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.network.health.SourceRequestContextHolder
import java.util.concurrent.ConcurrentHashMap
import org.apache.hc.client5.http.auth.AuthScope
import org.apache.hc.client5.http.config.RequestConfig
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.io.HttpClientConnectionManager
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.client5.http.ssl.ClientTlsStrategyBuilder
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier
import org.apache.hc.client5.http.ssl.TlsSocketStrategy
import org.apache.hc.client5.http.ssl.TrustAllStrategy
import org.apache.hc.core5.http.io.SocketConfig
import org.apache.hc.core5.ssl.SSLContexts
import org.apache.hc.core5.util.Timeout
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory
import org.springframework.stereotype.Component

/**
 * Builds and selects outbound HTTP channels from shared runtime configuration.
 *
 * @author RollW
 */
@Component
class ExternalHttpChannelRegistry(
    private val configProvider: ConfigProvider,
    private val cookieStoreProvider: ExternalHttpCookieStoreProvider,
    private val channelInitializers: List<ExternalHttpChannelInitializer>,
    private val pinnedDnsRouting: PinnedDnsRoutingImpl,
    private val tlsProfileFactory: TlsProfileFactory,
    private val contextHolder: SourceRequestContextHolder,
) : DisposableBean {

    private val channels = ConcurrentHashMap<String, ExternalHttpChannel>()

    fun select(): ExternalHttpChannel {
        val boundChannelId = contextHolder.current()?.channelId
        return if (boundChannelId != null) {
            channelById(boundChannelId)
        } else {
            selectBest(selectCandidates())
        }
    }

    fun select(channelId: String?): ExternalHttpChannel {
        if (channelId != null) {
            return channelById(channelId)
        }
        return select()
    }

    /**
     * Returns channels in transport-preferred order, including direct access as a final fallback
     * when that mode is enabled. Source health can then skip a suspended proxy and acquire a permit
     * for the next viable channel before the HTTP request starts.
     */
    fun selectionOrder(): List<ExternalHttpChannel> {
        val ordered = selectCandidates()
        if (!fallbackToDirect() || ordered.any(ExternalHttpChannel::isDirect)) {
            return ordered
        }
        return ordered + direct()
    }

    fun direct(): ExternalHttpChannel {
        return channel(ExternalHttpChannelSpec.direct())
    }

    fun fallbackToDirect(): Boolean {
        return configProvider[
            ExternalHttpConfigKeys.PROXY_FALLBACK_TO_DIRECT,
            ExternalHttpConfigKeys.DEFAULT_PROXY_FALLBACK_TO_DIRECT,
        ]
    }

    fun maxChannelAttempts(): Int {
        return configProvider[
            ExternalHttpConfigKeys.MAX_CHANNEL_ATTEMPTS,
            ExternalHttpConfigKeys.DEFAULT_MAX_CHANNEL_ATTEMPTS,
        ].coerceIn(1, ExternalHttpConfigKeys.MAX_CHANNEL_ATTEMPTS_LIMIT)
    }

    fun isInsecureTlsHost(host: String?): Boolean {
        val normalizedHost = host?.trim()?.lowercase() ?: return false
        if (normalizedHost.isEmpty()) {
            return false
        }
        val hosts = insecureTlsHosts()
        return hosts.contains(ExternalHttpConfigKeys.INSECURE_TLS_ALL_HOSTS) || hosts.contains(normalizedHost)
    }

    override fun destroy() {
        for (channel in channels.values) {
            runCatching { channel.close() }
        }
        channels.clear()
    }

    private fun channelById(id: String): ExternalHttpChannel {
        val configured = ExternalHttpChannelSpec.configured(configProvider)
            .firstOrNull { it.id == id }
        if (configured != null) {
            return channel(configured)
        }
        if (id == ExternalHttpChannelSpec.DIRECT_ID) {
            return direct()
        }
        logger.warn("Forced outbound HTTP channel '{}' is no longer configured; using direct channel", id)
        return direct()
    }

    private fun channel(spec: ExternalHttpChannelSpec): ExternalHttpChannel {
        return channels.computeIfAbsent(spec.id) { buildChannel(spec) }
    }

    private fun selectBest(candidates: List<ExternalHttpChannel>): ExternalHttpChannel {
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

    private fun selectCandidates(): List<ExternalHttpChannel> {
        val specs = ExternalHttpChannelSpec.configured(configProvider)
        val candidates = specs.map(::channel)
        val now = System.currentTimeMillis()
        val available = candidates.filter { it.isAvailable(now) }
        val pool = available.ifEmpty {
            if (fallbackToDirect()) {
                listOf(direct())
            } else {
                candidates
            }
        }
        return pool.sortedBy { it.score(now) }
    }

    private fun buildChannel(spec: ExternalHttpChannelSpec): ExternalHttpChannel {
        for (initializer in channelInitializers) {
            initializer.initialize(spec.id)
        }
        val tlsProfile = tlsProfileFactory.create()
        val connectionManagers = listOf(
            buildConnectionManager(spec, tlsProfile, insecureTls = false),
            buildConnectionManager(spec, tlsProfile, insecureTls = true),
        )
        val requestFactory = HttpComponentsClientHttpRequestFactory(
            buildHttpClient(spec, connectionManagers[0], redirectsEnabled = true),
        )
        val noRedirectRequestFactory = HttpComponentsClientHttpRequestFactory(
            buildHttpClient(spec, connectionManagers[0], redirectsEnabled = false),
        )
        val insecureRequestFactory = HttpComponentsClientHttpRequestFactory(
            buildHttpClient(spec, connectionManagers[1], redirectsEnabled = true),
        )
        val insecureNoRedirectRequestFactory = HttpComponentsClientHttpRequestFactory(
            buildHttpClient(spec, connectionManagers[1], redirectsEnabled = false),
        )
        return ExternalHttpChannel(
            spec,
            requestFactory,
            noRedirectRequestFactory,
            insecureRequestFactory,
            insecureNoRedirectRequestFactory,
            connectionManagers,
        )
    }

    private fun buildHttpClient(
        spec: ExternalHttpChannelSpec,
        connectionManager: HttpClientConnectionManager,
        redirectsEnabled: Boolean,
    ) = HttpClients.custom()
        .disableAutomaticRetries()
        .setConnectionManager(connectionManager)
        .setConnectionManagerShared(true)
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

    private fun buildConnectionManager(
        spec: ExternalHttpChannelSpec,
        tlsProfile: TlsProfile,
        insecureTls: Boolean,
    ) = PoolingHttpClientConnectionManagerBuilder.create()
        .apply {
            if (spec.isDirect) {
                setDnsResolver(pinnedDnsRouting)
            }
        }
        .setTlsSocketStrategy(tlsSocketStrategy(tlsProfile, insecureTls))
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

    private fun buildCredentialsProvider(spec: ExternalHttpChannelSpec): BasicCredentialsProvider {
        val provider = BasicCredentialsProvider()
        val proxy = spec.proxy
        if (proxy != null && proxy.hasCredentials && !proxy.isSocks) {
            provider.setCredentials(AuthScope(proxy.hostName, proxy.port), proxy.credentials)
        }
        return provider
    }

    private fun insecureTlsHosts(): Set<String> {
        val configured = configProvider[
            ExternalHttpConfigKeys.INSECURE_TLS_HOSTS,
            ExternalHttpConfigKeys.DEFAULT_INSECURE_TLS_HOSTS,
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

    private fun tlsSocketStrategy(tlsProfile: TlsProfile, insecureTls: Boolean): TlsSocketStrategy =
        ClientTlsStrategyBuilder.create()
            .apply {
                if (insecureTls) {
                    setSslContext(
                        SSLContexts.custom()
                            .loadTrustMaterial(null, TrustAllStrategy.INSTANCE)
                            .build(),
                    )
                    setHostnameVerifier(NoopHostnameVerifier.INSTANCE)
                }
            }
            .setCiphers(*tlsProfile.cipherSuites())
            .buildClassic()

    companion object {
        private val logger = LoggerFactory.getLogger(ExternalHttpChannelRegistry::class.java)
    }
}
