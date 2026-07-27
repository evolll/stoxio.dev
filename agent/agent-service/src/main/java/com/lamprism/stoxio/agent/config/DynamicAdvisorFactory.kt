package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.service.InvestmentAdvisor
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import dev.langchain4j.memory.chat.ChatMemoryProvider
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.service.AiServices
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * Builds advisors on demand for catalog profiles. Cached proxies retain a dynamic model delegate, so
 * editing a profile applies to the next request while profiles added after startup are immediately
 * usable.
 *
 * @author RollW
 */
@Component
class DynamicAdvisorFactory(
    private val aiModelProvider: AiModelProvider,
    private val chatMemoryProvider: ChatMemoryProvider,
    private val systemPromptProvider: SystemPromptProvider,
    private val agentSkillCatalog: AgentSkillCatalog,
    private val advisorTools: List<AdvisorTool>,
    private val headlessAdvisorTools: List<HeadlessAdvisorTool>,
) {

    private val streamingModels = ConcurrentHashMap<String, StreamingChatModel>()
    private val chatModels = ConcurrentHashMap<String, DynamicChatModel>()
    private val advisors = ConcurrentHashMap<String, InvestmentAdvisor>()
    private val headlessAdvisors = ConcurrentHashMap<String, InvestmentAdvisor>()

    fun streamingModel(modelResourceId: String): StreamingChatModel =
        streamingModels.computeIfAbsent(modelResourceId) {
            DynamicStreamingChatModel(aiModelProvider, it)
        }

    fun advisor(modelResourceId: String): InvestmentAdvisor =
        advisors.computeIfAbsent(modelResourceId) { createAdvisor(it, advisorTools) }

    fun headlessAdvisor(modelResourceId: String): InvestmentAdvisor =
        headlessAdvisors.computeIfAbsent(modelResourceId) { createAdvisor(it, headlessAdvisorTools) }

    fun chatModel(modelResourceId: String): DynamicChatModel =
        chatModels.computeIfAbsent(modelResourceId) { DynamicChatModel(aiModelProvider, it) }

    private fun createAdvisor(modelResourceId: String, tools: List<Any>): InvestmentAdvisor =
        AiServices.builder(InvestmentAdvisor::class.java)
            .chatModel(DynamicChatModel(aiModelProvider, modelResourceId))
            .chatMemoryProvider(chatMemoryProvider)
            .systemMessageProvider(systemPromptProvider)
            .tools(tools)
            .toolProvider(agentSkillCatalog.toolProvider())
            .build()
}
