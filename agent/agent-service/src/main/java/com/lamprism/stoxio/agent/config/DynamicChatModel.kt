package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.config.ConfigProvider
import dev.langchain4j.model.ModelProvider
import dev.langchain4j.model.chat.Capability
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.request.ChatRequestParameters
import dev.langchain4j.model.chat.response.ChatResponse
import dev.langchain4j.model.openai.OpenAiChatModel

/**
 * A [ChatModel] whose provider, endpoint, key and model name are resolved from the config system on
 * each call, so admin edits to agent.* take effect on the next turn without a restart.
 *
 * The underlying [OpenAiChatModel] is rebuilt only when one of those four values changes; the
 * delegate is cached and reused for as long as the config is stable. Crucially, no config is read at
 * construction time, so this model can be created during context startup before the database (the
 * lowest config layer) is migrated.
 *
 * DeepSeek speaks the OpenAI protocol, so the same OpenAiChatModel serves both providers; only the
 * base URL, key and model name differ.
 *
 * @author RollW
 */
class DynamicChatModel(
    private val configProvider: ConfigProvider,
) : ChatModel {

    private data class ModelKey(
        val provider: String,
        val baseUrl: String,
        val apiKey: String,
        val modelName: String,
    )

    private val lock = Any()

    @Volatile
    private var cachedKey: ModelKey? = null

    @Volatile
    private var delegate: ChatModel? = null

    override fun chat(request: ChatRequest): ChatResponse = resolve().chat(request)

    override fun defaultRequestParameters(): ChatRequestParameters = resolve().defaultRequestParameters()

    override fun provider(): ModelProvider = resolve().provider()

    override fun supportedCapabilities(): Set<Capability> = resolve().supportedCapabilities()

    /**
     * Returns the delegate built from the current config, rebuilding it only when the resolved key
     * changed. Double-checked locking keeps the common (unchanged) path lock-free.
     */
    private fun resolve(): ChatModel {
        val key = currentKey()
        val current = delegate
        if (current != null && key == cachedKey) {
            return current
        }
        return synchronized(lock) {
            if (delegate == null || key != cachedKey) {
                delegate = build(key)
                cachedKey = key
            }
            delegate!!
        }
    }

    private fun currentKey(): ModelKey = ModelKey(
        provider = configProvider.get(AgentConfigKeys.PROVIDER, "openai"),
        baseUrl = configProvider.get(AgentConfigKeys.BASE_URL, "https://api.openai.com/v1"),
        // OpenAiChatModel rejects a null key; the placeholder lets the app serve non-AI endpoints
        // without a configured key, while any real call fails clearly as unauthorized.
        apiKey = configProvider.get(AgentConfigKeys.API_KEY) ?: PLACEHOLDER_KEY,
        modelName = configProvider.get(AgentConfigKeys.MODEL_NAME, "gpt-4o-mini"),
    )

    private fun build(key: ModelKey): ChatModel =
        OpenAiChatModel.builder()
            .baseUrl(key.baseUrl)
            .apiKey(key.apiKey)
            .modelName(key.modelName)
            .returnThinking(true)
            .sendThinking(true)
            .build()

    companion object {
        private const val PLACEHOLDER_KEY = "not-configured"
    }
}
