package com.lamprism.stoxio.agent.config

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import com.lamprism.stoxio.agent.service.InvestmentAdvisor
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import dev.langchain4j.memory.chat.ChatMemoryProvider
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.service.AiServices
import java.time.Duration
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

    private val streamingModels: Cache<AiModelRuntimeConfiguration, StreamingChatModel> = modelCache()
    private val chatModels: Cache<String, DynamicChatModel> = modelCache()
    private val advisors: Cache<String, InvestmentAdvisor> = modelCache()
    private val headlessAdvisors: Cache<String, InvestmentAdvisor> = modelCache()

    fun streamingModel(modelResourceId: String): StreamingChatModel {
        val configuration = aiModelProvider.resolve(modelResourceId)
            ?: throw IllegalStateException("No enabled AI model configured for resource ID $modelResourceId.")
        return streamingModel(configuration)
    }

    fun streamingModel(configuration: AiModelRuntimeConfiguration): StreamingChatModel =
        streamingModels.get(configuration) { ConfiguredStreamingChatModel(it) }

    fun advisor(modelResourceId: String): InvestmentAdvisor =
        advisors.get(modelResourceId) { createAdvisor(it, advisorTools) }

    fun headlessAdvisor(modelResourceId: String): InvestmentAdvisor =
        headlessAdvisors.get(modelResourceId) { createAdvisor(it, headlessAdvisorTools) }

    fun chatModel(modelResourceId: String): DynamicChatModel =
        chatModels.get(modelResourceId) { DynamicChatModel(aiModelProvider, it) }

    private fun <K : Any, T : Any> modelCache(): Cache<K, T> = Caffeine.newBuilder()
        .maximumSize(MAX_CACHED_MODEL_IDS)
        .expireAfterAccess(MODEL_CACHE_TTL)
        .build()

    private fun createAdvisor(modelResourceId: String, tools: List<Any>): InvestmentAdvisor =
        AiServices.builder(InvestmentAdvisor::class.java)
            .chatModel(DynamicChatModel(aiModelProvider, modelResourceId))
            .chatMemoryProvider(chatMemoryProvider)
            .systemMessageProvider(systemPromptProvider)
            .tools(tools)
            .toolProvider(agentSkillCatalog.toolProvider())
            .build()

    private companion object {
        private const val MAX_CACHED_MODEL_IDS = 128L
        private val MODEL_CACHE_TTL = Duration.ofHours(1)
    }
}
