package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Configuration items for the shared market HTTP client.
 *
 * @author RollW
 */
@Component
object MarketHttpConfigKeys : ConfigSpecificationSupplier {

    const val DEFAULT_PROXY_FALLBACK_TO_DIRECT = false
    const val INSECURE_TLS_ALL_HOSTS = "*"
    val DEFAULT_INSECURE_TLS_HOSTS = setOf("www.swsresearch.com")

    /**
     * Proxy endpoints used by the shared market data RestClient. Blank means direct connection.
     * Multiple entries are selected round-robin per request. Credentials may be embedded per HTTP proxy.
     */
    @JvmField
    val PROXIES: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet("market.http.proxies"))
            .description(
                "Proxy endpoints for market data HTTP requests. " +
                        "Use direct, host:port, http://host:port, https://host:port, " +
                        "socks5://host:port, or http://username:password@host:port. " +
                        "Multiple entries form a round-robin channel pool."
            )
            .secret()
            .build()

    @JvmField
    val PROXY_FALLBACK_TO_DIRECT: AttributedConfigSpecification<Boolean, String> =
        ConfigSpecificationBuilder(ConfigKey.ofBoolean("market.http.proxy-fallback-to-direct"))
            .defaultValue(DEFAULT_PROXY_FALLBACK_TO_DIRECT)
            .description("Retry market HTTP requests directly when the selected proxy channel fails")
            .build()

    @JvmField
    val INSECURE_TLS_HOSTS: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet("market.http.insecure-tls-hosts"))
            .defaultValue(DEFAULT_INSECURE_TLS_HOSTS)
            .description(
                "Market data host names that should skip TLS certificate and hostname verification. " +
                        "Use '*' to allow this for every market data host."
            )
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(PROXIES, PROXY_FALLBACK_TO_DIRECT, INSECURE_TLS_HOSTS)
}
