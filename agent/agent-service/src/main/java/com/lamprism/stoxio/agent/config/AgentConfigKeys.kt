package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.service.AdvisorSystemPrompt
import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Configuration keys for the AI provider. Model and provider selection live here, in the
 * self-built config system, so they are user-tunable at runtime and never exposed through
 * Spring Boot's langchain4j properties.
 *
 * @author RollW
 */
@Component
class AgentConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(PROVIDER, BASE_URL, API_KEY, MODEL_NAME, SYSTEM_PROMPT, CONTEXT_WINDOW)

    companion object {
        val PROVIDER: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.provider"))
                .defaultValue("openai")
                .valueEntries(listOf("openai", "deepseek"))
                .description("Active LLM provider: openai or deepseek (OpenAI-compatible).")
                .supportedSources(ConfigSource.VALUES)
                .build()

        val BASE_URL: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.base-url"))
                .defaultValue("https://api.openai.com/v1")
                .description("Base URL of the OpenAI-compatible endpoint.")
                .supportedSources(ConfigSource.VALUES)
                .build()

        val API_KEY: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.api-key"))
                .description("API key for the active provider.")
                .secret(true)
                .supportedSources(ConfigSource.VALUES)
                .build()

        val MODEL_NAME: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.model-name"))
                .defaultValue("gpt-4o-mini")
                .description("Chat model name for the active provider.")
                .supportedSources(ConfigSource.VALUES)
                .build()

        val SYSTEM_PROMPT: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.system-prompt"))
                .defaultValue(AdvisorSystemPrompt.TEXT)
                .description(
                    "Advisor system prompt template, rendered per turn. Supports interpolation of " +
                        "{{current_date}}, {{current_time}}, {{current_date_time}} (auto), plus " +
                        "{{username}} and {{preferences}} of the asking user."
                )
                .supportedSources(ConfigSource.VALUES)
                .build()

        val CONTEXT_WINDOW: AttributedConfigSpecification<Int, String> =
            ConfigSpecificationBuilder(ConfigKey.ofInt("agent.context-window"))
                .defaultValue(128000)
                .description(
                    "Model context window in tokens. Compaction thresholds and the displayed " +
                        "context-usage percentage are computed against it."
                )
                .supportedSources(ConfigSource.VALUES)
                .build()
    }
}
