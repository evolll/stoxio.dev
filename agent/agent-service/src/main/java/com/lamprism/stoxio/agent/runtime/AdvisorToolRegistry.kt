package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.config.AgentSkillCatalog
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import dev.langchain4j.data.message.ChatMessage
import dev.langchain4j.data.message.UserMessage
import dev.langchain4j.invocation.InvocationContext
import dev.langchain4j.service.tool.AiServiceTool
import dev.langchain4j.service.tool.ToolProviderRequest
import dev.langchain4j.service.tool.ToolService
import org.springframework.stereotype.Component

/**
 * LangChain4j-compatible tool registry for the advisor runtime.
 *
 * @author RollW
 */
@Component
class AdvisorToolRegistry(
    tools: List<AdvisorTool>,
    headlessTools: List<HeadlessAdvisorTool>,
    agentSkillCatalog: AgentSkillCatalog,
) {

    private val staticTools: List<AiServiceTool>
    private val headlessStaticTools: List<AiServiceTool>
    private val skillToolProvider = agentSkillCatalog.toolProvider()

    init {
        val aiServiceTools = tools.flatMap { tool -> ToolService.findTools(tool) }
        val headlessAiServiceTools = headlessTools.flatMap { tool -> ToolService.findTools(tool) }
        validateUniqueNames(aiServiceTools)
        validateUniqueNames(headlessAiServiceTools)
        staticTools = aiServiceTools
        headlessStaticTools = headlessAiServiceTools
        validateNoCollisions(staticTools, skillTools("startup"))
        validateNoCollisions(headlessStaticTools, skillTools("startup"))
    }

    internal fun snapshot(
        conversationId: String,
        messages: List<ChatMessage>,
        headless: Boolean = false,
    ): AdvisorToolSnapshot {
        val dynamicTools = skillTools(conversationId, messages)
        val selectedStaticTools = if (headless) headlessStaticTools else staticTools
        validateNoCollisions(selectedStaticTools, dynamicTools)
        val allTools = selectedStaticTools + dynamicTools
        return AdvisorToolSnapshot(
            specifications = allTools.map { it.toolSpecification() },
            executors = allTools.associate { it.name() to it.toolExecutor() },
            returnBehaviors = allTools.associate { it.name() to it.returnBehavior() },
        )
    }

    private fun skillTools(
        conversationId: String,
        messages: List<ChatMessage> = emptyList(),
    ): List<AiServiceTool> {
        val userMessage = messages.filterIsInstance<UserMessage>().lastOrNull() ?: UserMessage.from("")
        val invocationContext = InvocationContext.builder()
            .chatMemoryId(conversationId)
            .build<InvocationContext>()
        val request = ToolProviderRequest.builder()
            .invocationContext(invocationContext)
            .userMessage(userMessage)
            .messages(messages)
            .build()
        return skillToolProvider.provideTools(request)?.aiServiceTools().orEmpty()
    }

    private fun validateUniqueNames(tools: List<AiServiceTool>) {
        val names = mutableSetOf<String>()
        for (tool in tools) {
            if (!names.add(tool.name())) {
                throw IllegalStateException("Duplicate advisor tool name: ${tool.name()}")
            }
        }
    }

    private fun validateNoCollisions(
        staticTools: List<AiServiceTool>,
        dynamicTools: List<AiServiceTool>,
    ) {
        val staticNames = staticTools.map { it.name() }.toSet()
        val collision = dynamicTools.firstOrNull { it.name() in staticNames }
        if (collision != null) {
            throw IllegalStateException("Advisor skill tool conflicts with business tool: ${collision.name()}")
        }
        validateUniqueNames(dynamicTools)
    }
}
