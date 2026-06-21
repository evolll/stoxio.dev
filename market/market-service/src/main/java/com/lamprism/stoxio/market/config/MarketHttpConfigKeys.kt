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

    /**
     * Proxy endpoints used by the shared market data RestClient. Blank means direct connection.
     * Multiple entries are selected round-robin per request.
     */
    @JvmField
    val PROXIES: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet("market.http.proxies"))
            .description(
                "Proxy endpoints for market data HTTP requests. " +
                    "Use host:port or scheme://host:port. Multiple entries form a round-robin proxy pool."
            )
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(PROXIES)
}
