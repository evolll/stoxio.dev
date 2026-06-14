package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.config.ConfigProvider
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.StreamingChatModel
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Exposes the chat model as a [DynamicChatModel] so provider, base URL, key and model name come from
 * the self-built config system (conf/stoxio.toml, environment or database) and stay user-tunable at
 * runtime, never from Spring Boot's langchain4j properties.
 *
 * The bean method does not read config: [DynamicChatModel] resolves it lazily on each call. This
 * keeps context startup free of any database read, which matters because the database is the lowest
 * config layer and is only migrated by Liquibase during startup.
 *
 * @author RollW
 */
@Configuration
class ConfiguredChatModelProducer(
    private val configProvider: ConfigProvider,
) {

    @Bean
    fun chatModel(): ChatModel = DynamicChatModel(configProvider)

    @Bean
    fun streamingChatModel(): StreamingChatModel = DynamicStreamingChatModel(configProvider)
}
