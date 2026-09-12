package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.config.ConfigProvider
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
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
) : DisposableBean, ExternalHttpChannelQuery {

    private val channels = ConcurrentHashMap<String, ExternalHttpChannel>()

    fun select(): ExternalHttpChannel {
        return selectBest(selectCandidates())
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

    override fun listAll(): List<ExternalHttpChannelInfo> {
        val specs = ExternalHttpChannelSpec.configured(configProvider).toMutableList()
        if (fallbackToDirect() && specs.none(ExternalHttpChannelSpec::isDirect)) {
            specs.add(ExternalHttpChannelSpec.direct())
        }
        return specs.map { spec ->
            val proxy = spec.proxy
            ExternalHttpChannelInfo(
                id = spec.id,
                direct = spec.isDirect,
                scheme = proxy?.scheme?.uriScheme,
                host = proxy?.hostName,
                port = proxy?.port,
                hasCredentials = proxy?.hasCredentials == true,
            )
        }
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
        return ExternalHttpChannel(
            spec,
            ExternalHttpChannelClientPool(spec, cookieStoreProvider, pinnedDnsRouting),
        )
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

    companion object {
        private val logger = LoggerFactory.getLogger(ExternalHttpChannelRegistry::class.java)
    }
}
