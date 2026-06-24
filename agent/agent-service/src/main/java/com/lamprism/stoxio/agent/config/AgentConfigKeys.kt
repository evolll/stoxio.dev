package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.service.AdvisorSystemPrompt
import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Agent configuration keys. Model connection details (provider, base URL, API key, model name) have
 * moved to the [AiModelEntity] catalog so each tier can be backed by a different model; the active
 * model is resolved from the catalog at call time.
 *
 * @author RollW
 */
@Component
class AgentConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(SYSTEM_PROMPT)

    companion object {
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
    }
}
