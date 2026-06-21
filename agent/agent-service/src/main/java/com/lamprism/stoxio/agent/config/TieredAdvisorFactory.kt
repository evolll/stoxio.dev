package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.service.InvestmentAdvisor
import com.lamprism.stoxio.agent.service.StreamingInvestmentAdvisor
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import dev.langchain4j.memory.chat.ChatMemoryProvider
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.service.AiServices
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Builds per-tier advisor proxies at startup. Interactive advisors receive the full tool set, while
 * headless advisors receive only tools that are safe for background runs.
 *
 * @author RollW
 */
@Configuration
class TieredAdvisorFactory(
    private val provider: AiModelProvider,
    private val chatMemoryProvider: ChatMemoryProvider,
    private val systemPromptProvider: SystemPromptProvider,
) {

    @Bean
    fun streamingChatModels(): Map<AiModelTier, StreamingChatModel> =
        AiModelTier.entries.associateWith { tier -> DynamicStreamingChatModel(provider, tier) }

    @Bean
    fun streamingAdvisors(tools: List<AdvisorTool>): Map<AiModelTier, StreamingInvestmentAdvisor> =
        streamingChatModels().mapValues { (_, model) ->
            AiServices.builder(StreamingInvestmentAdvisor::class.java)
                .streamingChatModel(model)
                .chatMemoryProvider(chatMemoryProvider)
                .systemMessageProvider(systemPromptProvider)
                .tools(tools)
                .build()
        }

    @Bean
    fun advisors(tools: List<AdvisorTool>): Map<AiModelTier, InvestmentAdvisor> =
        AiModelTier.entries.associateWith { tier ->
            AiServices.builder(InvestmentAdvisor::class.java)
                .chatModel(DynamicChatModel(provider, tier))
                .chatMemoryProvider(chatMemoryProvider)
                .systemMessageProvider(systemPromptProvider)
                .tools(tools)
                .build()
        }

    @Bean
    fun headlessAdvisors(tools: List<HeadlessAdvisorTool>): Map<AiModelTier, InvestmentAdvisor> =
        AiModelTier.entries.associateWith { tier ->
            AiServices.builder(InvestmentAdvisor::class.java)
                .chatModel(DynamicChatModel(provider, tier))
                .chatMemoryProvider(chatMemoryProvider)
                .systemMessageProvider(systemPromptProvider)
                .tools(tools)
                .build()
        }
}
