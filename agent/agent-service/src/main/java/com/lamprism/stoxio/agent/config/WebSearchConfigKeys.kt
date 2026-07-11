package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Credential configuration for optional web search APIs.
 *
 * @author RollW
 */
@Component
class WebSearchConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = SPECIFICATIONS

    companion object {
        const val DEFAULT_BLANK = ""

        @JvmField
        val BRAVE_API_KEY: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.web-search.brave-api-key"))
                .defaultValue(DEFAULT_BLANK)
                .description("Brave Search API key; blank disables the official Brave API source")
                .secret()
                .build()

        @JvmField
        val GOOGLE_API_KEY: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.web-search.google.api-key"))
                .defaultValue(DEFAULT_BLANK)
                .description("Google Custom Search API key; blank disables the Google source")
                .secret()
                .build()

        @JvmField
        val GOOGLE_SEARCH_ENGINE_ID: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.web-search.google.search-engine-id"))
                .defaultValue(DEFAULT_BLANK)
                .description("Google Programmable Search Engine identifier; blank disables the Google source")
                .build()

        private val SPECIFICATIONS: List<AttributedConfigSpecification<*, *>> = listOf(
            BRAVE_API_KEY,
            GOOGLE_API_KEY,
            GOOGLE_SEARCH_ENGINE_ID,
        )
    }
}
