package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.tls.BrowserTlsSocketStrategy
import com.lamprism.stoxio.network.tls.ChromeTlsProfile
import java.util.concurrent.atomic.AtomicReferenceArray
import org.apache.hc.client5.http.DnsResolver
import org.apache.hc.client5.http.auth.AuthScope
import org.apache.hc.client5.http.config.RequestConfig
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.client5.http.io.HttpClientConnectionManager
import org.apache.hc.client5.http.ssl.TlsSocketStrategy
import org.apache.hc.core5.http.io.SocketConfig
import org.apache.hc.core5.util.Timeout
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory

/**
 * Owns the HTTP clients, connection pools, and request-mode cache for one outbound channel.
 *
 * @author RollW
 */
internal class ExternalHttpChannelClientPool(
    private val spec: ExternalHttpChannelSpec,
    private val cookieStoreProvider: ExternalHttpCookieStoreProvider,
    private val pinnedDnsRouting: DnsResolver,
) {

    private val requestFactories = AtomicReferenceArray<HttpComponentsClientHttpRequestFactory>(
        ChannelRequestMode.entries.size,
    )
    private val connectionManagers = AtomicReferenceArray<HttpClientConnectionManager>(TLS_MODE_COUNT)
    private val creationLock = Any()

    fun requestFactory(mode: ChannelRequestMode): HttpComponentsClientHttpRequestFactory {
        val cachedFactory = requestFactories.get(mode.ordinal)
        if (cachedFactory != null) {
            return cachedFactory
        }
        synchronized(creationLock) {
            val existingFactory = requestFactories.get(mode.ordinal)
            if (existingFactory != null) {
                return existingFactory
            }
            val connectionManager = connectionManager(mode.insecureTls)
            val createdFactory = HttpComponentsClientHttpRequestFactory(
                buildHttpClient(connectionManager, mode.redirectsEnabled),
            )
            requestFactories.set(mode.ordinal, createdFactory)
            return createdFactory
        }
    }

    fun close() {
        synchronized(creationLock) {
            for (index in 0 until requestFactories.length()) {
                requestFactories.getAndSet(index, null)?.destroy()
            }
            for (index in 0 until connectionManagers.length()) {
                connectionManagers.getAndSet(index, null)?.close()
            }
        }
    }

    private fun connectionManager(insecureTls: Boolean): HttpClientConnectionManager {
        val index = if (insecureTls) INSECURE_TLS_INDEX else VERIFIED_TLS_INDEX
        val existingConnectionManager = connectionManagers.get(index)
        if (existingConnectionManager != null) {
            return existingConnectionManager
        }
        val createdConnectionManager = buildConnectionManager(insecureTls)
        connectionManagers.set(index, createdConnectionManager)
        return createdConnectionManager
    }

    private fun buildHttpClient(
        connectionManager: HttpClientConnectionManager,
        redirectsEnabled: Boolean,
    ) = HttpClients.custom()
        .disableAutomaticRetries()
        .setConnectionManager(connectionManager)
        .setConnectionManagerShared(true)
        .setDefaultCookieStore(cookieStoreProvider.cookieStore(spec.id))
        .setDefaultCredentialsProvider(buildCredentialsProvider())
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

    private fun buildConnectionManager(insecureTls: Boolean) = PoolingHttpClientConnectionManagerBuilder.create()
        .apply {
            if (spec.isDirect) {
                setDnsResolver(pinnedDnsRouting)
            }
        }
        .setTlsSocketStrategy(tlsSocketStrategy(insecureTls))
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

    private fun buildCredentialsProvider(): BasicCredentialsProvider {
        val provider = BasicCredentialsProvider()
        val proxy = spec.proxy
        if (proxy != null && proxy.hasCredentials && !proxy.isSocks) {
            provider.setCredentials(AuthScope(proxy.hostName, proxy.port), proxy.credentials)
        }
        return provider
    }

    private fun tlsSocketStrategy(insecureTls: Boolean): TlsSocketStrategy =
        BrowserTlsSocketStrategy(CHROME_TLS_PROFILE, insecureTls)

    companion object {
        private const val VERIFIED_TLS_INDEX = 0
        private const val INSECURE_TLS_INDEX = 1
        private const val TLS_MODE_COUNT = 2
        private val CHROME_TLS_PROFILE = ChromeTlsProfile()
    }
}
