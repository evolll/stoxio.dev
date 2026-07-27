package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Configuration items for shared outbound HTTP access.
 *
 * @author RollW
 */
@Component
object ExternalHttpConfigKeys : ConfigSpecificationSupplier {

    const val DEFAULT_PROXY_FALLBACK_TO_DIRECT = false
    const val INSECURE_TLS_ALL_HOSTS = "*"
    val DEFAULT_INSECURE_TLS_HOSTS = setOf("www.swsresearch.com")

    @JvmField
    val PROXIES: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet("http.egress.proxies"))
            .description(
                "Proxy endpoints for outbound HTTP requests. " +
                        "Use direct, host:port, http://host:port, https://host:port, " +
                        "socks5://host:port, or http://username:password@host:port. " +
                        "Multiple entries form a channel pool."
            )
            .secret()
            .build()

    @JvmField
    val PROXY_FALLBACK_TO_DIRECT: AttributedConfigSpecification<Boolean, String> =
        ConfigSpecificationBuilder(ConfigKey.ofBoolean("http.egress.proxy-fallback-to-direct"))
            .defaultValue(DEFAULT_PROXY_FALLBACK_TO_DIRECT)
            .description("Include direct access as the final fallback after configured proxy channels fail")
            .build()

    @JvmField
    val INSECURE_TLS_HOSTS: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet("http.egress.insecure-tls-hosts"))
            .defaultValue(DEFAULT_INSECURE_TLS_HOSTS)
            .description(
                "Outbound host names that should skip TLS certificate and hostname verification. " +
                        "Use '*' to allow this for every outbound HTTP host."
            )
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(PROXIES, PROXY_FALLBACK_TO_DIRECT, INSECURE_TLS_HOSTS)
}
