package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import java.util.concurrent.atomic.AtomicInteger
import org.apache.hc.client5.http.impl.routing.DefaultRoutePlanner
import org.apache.hc.core5.http.HttpException
import org.apache.hc.core5.http.HttpHost
import org.apache.hc.core5.http.protocol.HttpContext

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
        val proxies = HttpProxyEndpoint.configured(configProvider)
        if (proxies.isEmpty()) {
            return null
        }
        val index = Math.floorMod(nextProxyIndex.getAndIncrement(), proxies.size)
        return proxies[index].host
    }
}
