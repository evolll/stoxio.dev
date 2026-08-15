package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Resource limits for public web page retrieval.
 *
 * @author RollW
 */
@Component
object WebFetchConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = SPECIFICATIONS

    const val DEFAULT_CACHE_MAX_BYTES = 8L * 1024 * 1024
    const val DEFAULT_CACHE_TTL_SECONDS = 5L * 60

    @JvmField
    val CACHE_MAX_BYTES: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("agent.web-fetch.cache.max-bytes"))
            .defaultValue(DEFAULT_CACHE_MAX_BYTES)
            .description("Maximum estimated bytes retained for readable web pages; zero disables caching")
            .build()

    @JvmField
    val CACHE_TTL_SECONDS: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("agent.web-fetch.cache.ttl-seconds"))
            .defaultValue(DEFAULT_CACHE_TTL_SECONDS)
            .description("Seconds a cached readable web page remains available after its last access; successful fetches are cached to survive upstream or proxy instability")
            .build()

    private val SPECIFICATIONS: List<AttributedConfigSpecification<*, *>> = listOf(
        CACHE_MAX_BYTES,
        CACHE_TTL_SECONDS,
    )
}
