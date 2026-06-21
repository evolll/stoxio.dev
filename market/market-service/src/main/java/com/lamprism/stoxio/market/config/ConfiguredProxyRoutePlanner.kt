package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import java.net.URISyntaxException
import java.util.concurrent.atomic.AtomicInteger
import org.apache.hc.client5.http.impl.routing.DefaultRoutePlanner
import org.apache.hc.core5.http.HttpException
import org.apache.hc.core5.http.HttpHost
import org.apache.hc.core5.http.protocol.HttpContext
import org.slf4j.logger

/**
 * Chooses a proxy for each shared market HTTP request from runtime configuration.
 *
 * @author RollW
 */
internal class ConfiguredProxyRoutePlanner(
    private val configProvider: ConfigProvider,
) : DefaultRoutePlanner(null) {

    private val nextProxyIndex = AtomicInteger()

    @Throws(HttpException::class)
    override fun determineProxy(target: HttpHost, context: HttpContext): HttpHost? {
        val proxies = configuredProxies()
        if (proxies.isEmpty()) {
            return null
        }
        val index = Math.floorMod(nextProxyIndex.getAndIncrement(), proxies.size)
        return proxies[index]
    }

    private fun configuredProxies(): List<HttpHost> {
        return (configProvider[MarketHttpConfigKeys.PROXIES] ?: emptySet())
            .asSequence()
            .map { it.trim() }
            .mapNotNull { parseProxy(it) }
            .toList()
    }

    private fun parseProxy(value: String): HttpHost? {
        if (value.isEmpty()) {
            return null
        }

        val proxy = try {
            HttpHost.create(value)
        } catch (e: URISyntaxException) {
            logger.debug("Ignoring invalid market HTTP proxy '{}'", value, e)
            return null
        } catch (e: IllegalArgumentException) {
            logger.debug("Ignoring invalid market HTTP proxy '{}'", value, e)
            return null
        }

        if (proxy.port <= 0) {
            logger.debug("Ignoring market HTTP proxy '{}' without an explicit port", value)
            return null
        }
        if (proxy.schemeName != HTTP_SCHEME && proxy.schemeName != HTTPS_SCHEME) {
            logger.debug("Ignoring market HTTP proxy '{}' with unsupported scheme '{}'", value, proxy.schemeName)
            return null
        }
        return proxy
    }

    companion object {
        private const val HTTP_SCHEME = "http"
        private const val HTTPS_SCHEME = "https"

        private val logger = logger<ConfiguredProxyRoutePlanner>()
    }
}
