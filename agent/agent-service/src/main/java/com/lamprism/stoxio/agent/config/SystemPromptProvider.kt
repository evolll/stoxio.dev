package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.service.AdvisorSystemPrompt
import com.lamprism.stoxio.config.ConfigProvider
import java.util.function.Function
import org.springframework.stereotype.Component

/**
 * Supplies the advisor's static system prompt. Dynamic user context is carried by persisted
 * conversation context messages so provider prompt caches can reuse the stable prefix.
 *
 * @author RollW
 */
@Component
class SystemPromptProvider(
    private val configProvider: ConfigProvider,
    private val agentSkillCatalog: AgentSkillCatalog,
) : Function<Any, String> {

    override fun apply(memoryId: Any): String = buildString {
        append(configProvider[AgentConfigKeys.SYSTEM_PROMPT, AdvisorSystemPrompt.TEXT])
        append("\n\n")
        append("<skills>\n")
        append(agentSkillCatalog.formatAvailableSkills())
        append("\nWhen the request matches a listed skill, activate it first with the `activate_skill` tool before following its instructions.\n")
        append("</skills>")
    }
}
