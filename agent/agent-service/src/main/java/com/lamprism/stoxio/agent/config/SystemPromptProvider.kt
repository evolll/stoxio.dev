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
) : Function<Any, String> {

    override fun apply(memoryId: Any): String =
        configProvider[AgentConfigKeys.SYSTEM_PROMPT, AdvisorSystemPrompt.TEXT]
}
