package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler
import java.util.concurrent.locks.ReentrantLock

/**
 * A [StreamingChatModel] that resolves one profile from the model catalog.
 * The delegate is cached by its complete effective configuration and rebuilt
 * when the profile changes, so admin edits take effect on the next turn.
 *
 * @author RollW
 */
class DynamicStreamingChatModel(
    private val provider: AiModelProvider,
    private val modelResourceId: String,
) : StreamingChatModel {

    private val lock = ReentrantLock()

    @Volatile
    private var cachedConfiguration: AiModelRuntimeConfiguration? = null

    @Volatile
    private var delegate: StreamingChatModel? = null

    override fun chat(request: ChatRequest, handler: StreamingChatResponseHandler) =
        resolve().chat(request, handler)

    private fun resolve(): StreamingChatModel {
        val configuration = currentConfiguration()
        val current = delegate
        if (current != null && configuration == cachedConfiguration) {
            return current
        }
        lock.lock()
        return try {
            if (delegate == null || configuration != cachedConfiguration) {
                delegate = AiModelAdapterRegistry.streamingModel(configuration)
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
