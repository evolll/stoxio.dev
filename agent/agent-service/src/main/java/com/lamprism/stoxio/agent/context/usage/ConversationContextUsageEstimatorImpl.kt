package com.lamprism.stoxio.agent.context.usage

import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.runtime.AdvisorRequestContext
import com.lamprism.stoxio.agent.runtime.AdvisorRequestContextBuilder
import dev.langchain4j.agent.tool.ToolSpecification
import dev.langchain4j.model.openai.OpenAiTokenCountEstimator
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Estimates the current model context size from the projected conversation window. The projection is
 * the same summary-plus-tail view that the next advisor request will read from memory.
 *
 * @author RollW
 */
@Component
class ConversationContextUsageEstimatorImpl internal constructor(
    private val requestContextBuilder: AdvisorRequestContextBuilder,
    private val aiModelProvider: AiModelProvider,
    private val objectMapper: ObjectMapper,
) : ConversationContextUsageEstimator {

    private val estimators = ConcurrentHashMap<String, OpenAiTokenCountEstimator>()
    private val toolTokenCounts = ConcurrentHashMap<ToolTokenCacheKey, Int>()

    override fun estimate(conversationId: String, modelResourceId: String): Int? {
        val context = requestContextBuilder.buildProjected(conversationId)
        if (context.messages.size <= 1) {
            return null
        }
        val modelName = aiModelProvider.resolve(modelResourceId)?.connection?.modelName.orEmpty()
        return estimate(modelName, context)
    }

    private fun estimate(modelName: String, context: AdvisorRequestContext): Int {
        val serializedTools = serializeTools(context.tools.specifications)
        val estimator = estimator(modelName)
        if (estimator == null) {
            return roughEstimate(context)
        }
        val toolFingerprint = fingerprint(serializedTools)
        val toolTokens = toolTokenCounts.computeIfAbsent(ToolTokenCacheKey(modelName, toolFingerprint)) {
            estimator.estimateTokenCountInText(serializedTools)
        }
        val messageTokens = runCatching { estimator.estimateTokenCountInMessages(context.messages) }
            .getOrNull()
        return messageTokens?.plus(toolTokens) ?: roughEstimate(context)
    }

    private fun estimator(modelName: String): OpenAiTokenCountEstimator? =
        runCatching { estimators.computeIfAbsent(modelName) { OpenAiTokenCountEstimator(it) } }
            .getOrNull()

    private fun roughEstimate(context: AdvisorRequestContext): Int =
        context.messages.sumOf { roughEstimate(it.toString()) } +
            roughEstimate(serializeTools(context.tools.specifications))

    private fun serializeTools(specifications: List<ToolSpecification>): String =
        specifications
            .sortedBy { it.name() }
            .joinToString("\n") { specification ->
                val json = objectMapper.readTree(specification.toJson())
                val selected = linkedMapOf<String, Any?>(
                    "name" to json.path("name").asString(),
                    "description" to json.path("description").asString(),
                    "parameters" to json.path("parameters"),
                )
                objectMapper.writeValueAsString(selected)
            }

    private fun fingerprint(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun roughEstimate(text: String): Int {
        if (text.isBlank()) {
            return 0
        }
        return (text.length + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN
    }

    companion object {
        private const val CHARS_PER_TOKEN = 4
    }

    private data class ToolTokenCacheKey(
        val modelName: String,
        val toolSetFingerprint: String,
    )
}
