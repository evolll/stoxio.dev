package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.service.InvestmentAdvisor
import com.lamprism.stoxio.agent.service.StreamingInvestmentAdvisor
import com.lamprism.stoxio.agent.tools.AdvisorTool
import dev.langchain4j.memory.chat.ChatMemoryProvider
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.service.AiServices
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Builds the declarative [InvestmentAdvisor] proxy with langchain4j's [AiServices]. The advisor
 * interface itself carries no implementation, so it would never be a Spring bean on its own; this
 * factory wires the model, the per-conversation chat memory, the per-request system prompt and
 * every tool the model may call.
 *
 * Tools are collected as the full set of [AdvisorTool] beans so adding a capability is a one-line
 * change (a new @Component implementing the marker) rather than editing this factory; the marker
 * keeps the injected set intentional, limited to classes that opted in.
 *
 * @author RollW
 */
@Configuration
class InvestmentAdvisorProducer {

    @Bean
    fun investmentAdvisor(
        chatModel: ChatModel,
        chatMemoryProvider: ChatMemoryProvider,
        systemPromptProvider: SystemPromptProvider,
        tools: List<AdvisorTool>,
    ): InvestmentAdvisor =
        AiServices.builder(InvestmentAdvisor::class.java)
            .chatModel(chatModel)
            .chatMemoryProvider(chatMemoryProvider)
            .systemMessageProvider(systemPromptProvider)
            .tools(tools)
            .build()

    @Bean
    fun streamingInvestmentAdvisor(
        streamingChatModel: StreamingChatModel,
        chatMemoryProvider: ChatMemoryProvider,
        systemPromptProvider: SystemPromptProvider,
        tools: List<AdvisorTool>,
    ): StreamingInvestmentAdvisor =
        AiServices.builder(StreamingInvestmentAdvisor::class.java)
            .streamingChatModel(streamingChatModel)
            .chatMemoryProvider(chatMemoryProvider)
            .systemMessageProvider(systemPromptProvider)
            .tools(tools)
            .build()
}
