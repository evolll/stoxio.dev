package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.config.ConfigProvider
import org.slf4j.LoggerFactory

/**
 * Runtime-selected outbound HTTP channel: either direct or a configured proxy endpoint.
 *
 * @author RollW
 */
class ExternalHttpChannelSpec private constructor(
    val id: String,
    val proxy: ExternalHttpProxyEndpoint?,
) {

    val isDirect: Boolean
        get() = proxy == null

    companion object {
        const val DIRECT_ID = "direct"

        private const val NONE_ID = "none"
        private const val LOCAL_ID = "local"

        private val logger = LoggerFactory.getLogger(ExternalHttpChannelSpec::class.java)

        fun direct(): ExternalHttpChannelSpec {
            return ExternalHttpChannelSpec(DIRECT_ID, null)
        }

        fun configured(configProvider: ConfigProvider): List<ExternalHttpChannelSpec> {
            val specs = (configProvider[ExternalHttpConfigKeys.PROXIES] ?: emptySet())
                .asSequence()
                .map { it.trim() }
                .mapNotNull(::parse)
                .distinctBy { it.id }
                .toList()
            if (specs.isEmpty()) {
                return listOf(direct())
            }
            return specs
        }

        fun parse(value: String): ExternalHttpChannelSpec? {
            if (value.isEmpty()) {
                return null
            }
            if (isDirectAlias(value)) {
                return direct()
            }

            val proxy = ExternalHttpProxyEndpoint.parse(value)
            if (proxy == null) {
                logger.warn("Ignoring invalid outbound HTTP proxy channel")
                return null
            }
            return ExternalHttpChannelSpec(proxy.id, proxy)
        }

        private fun isDirectAlias(value: String): Boolean {
            val normalized = value.lowercase()
            return normalized == DIRECT_ID || normalized == NONE_ID || normalized == LOCAL_ID
        }
    }
}
