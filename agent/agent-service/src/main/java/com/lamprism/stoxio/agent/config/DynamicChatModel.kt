package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.ModelProvider
import dev.langchain4j.model.chat.Capability
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.request.ChatRequestParameters
import dev.langchain4j.model.chat.response.ChatResponse
import java.util.concurrent.locks.ReentrantLock

/**
 * A [ChatModel] whose profile is resolved from the model catalog on each call.
 * It caches the delegate until the complete effective configuration changes, so
 * admin edits take effect on the next turn without a restart.
 *
 * @author RollW
 */
class DynamicChatModel(
    private val provider: AiModelProvider,
    private val modelResourceId: String,
) : ChatModel {

    private val lock = ReentrantLock()

    @Volatile
    private var cachedConfiguration: AiModelRuntimeConfiguration? = null

    @Volatile
    private var delegate: ChatModel? = null

    override fun chat(request: ChatRequest): ChatResponse = resolve().chat(request)

    override fun defaultRequestParameters(): ChatRequestParameters = resolve().defaultRequestParameters()

    override fun provider(): ModelProvider = resolve().provider()

    override fun supportedCapabilities(): Set<Capability> = resolve().supportedCapabilities()

    private fun resolve(): ChatModel {
        val configuration = currentConfiguration()
        val current = delegate
        if (current != null && configuration == cachedConfiguration) {
            return current
        }
        lock.lock()
        return try {
            if (delegate == null || configuration != cachedConfiguration) {
                delegate = AiModelAdapterRegistry.chatModel(configuration)
                cachedConfiguration = configuration
            }
            delegate!!
        } finally {
            lock.unlock()
        }
    }

    private fun currentConfiguration(): AiModelRuntimeConfiguration {
        val configuration = provider.resolve(modelResourceId)
            ?: throw IllegalStateException("No enabled AI model configured for resource ID $modelResourceId.")
        return configuration
    }
}
