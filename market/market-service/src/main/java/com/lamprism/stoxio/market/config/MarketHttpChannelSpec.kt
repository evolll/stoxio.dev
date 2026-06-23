package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import org.slf4j.LoggerFactory

/**
 * Runtime-selected outbound HTTP channel: either direct or a configured proxy endpoint.
 *
 * @author RollW
 */
internal class MarketHttpChannelSpec private constructor(
    val id: String,
    val proxy: HttpProxyEndpoint?,
) {

    val isDirect: Boolean
        get() = proxy == null

    companion object {
        const val DIRECT_ID = "direct"

        private const val NONE_ID = "none"
        private const val LOCAL_ID = "local"

        private val logger = LoggerFactory.getLogger(MarketHttpChannelSpec::class.java)

        fun direct(): MarketHttpChannelSpec {
            return MarketHttpChannelSpec(DIRECT_ID, null)
        }

        fun configured(configProvider: ConfigProvider): List<MarketHttpChannelSpec> {
            val specs = (configProvider[MarketHttpConfigKeys.PROXIES] ?: emptySet())
                .asSequence()
                .map { it.trim() }
                .mapNotNull { parse(it) }
                .distinctBy { it.id }
                .toList()
            if (specs.isEmpty()) {
                return listOf(direct())
            }
            return specs
        }

        fun parse(value: String): MarketHttpChannelSpec? {
            if (value.isEmpty()) {
                return null
            }
            if (isDirectAlias(value)) {
                return direct()
            }

            val proxy = HttpProxyEndpoint.parse(value)
            if (proxy == null) {
                logger.warn("Ignoring invalid market HTTP proxy channel")
                return null
            }
            return MarketHttpChannelSpec(proxy.id, proxy)
        }

        private fun isDirectAlias(value: String): Boolean {
            val normalized = value.lowercase()
            return normalized == DIRECT_ID || normalized == NONE_ID || normalized == LOCAL_ID
        }
    }
}
