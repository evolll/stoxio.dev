package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelConnection
import com.lamprism.stoxio.agent.model.AiModelExecution
import com.lamprism.stoxio.agent.model.AiModelPricing
import com.lamprism.stoxio.common.id.IdentifierGenerator
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Seeds the catalog with one default profile when no profile exists. It never changes a configured or
 * migrated catalog.
 *
 * Uses hardcoded defaults for the connection details (OpenAI endpoint, empty API key). Operators
 * customize the backing model through the operations console after the first start.
 *
 * @author RollW
 */
@Component
class AiModelSeeder(
    private val repository: AiModelRepository,
    private val identifierGenerator: IdentifierGenerator,
) {

    private val logger = LoggerFactory.getLogger(AiModelSeeder::class.java)

    companion object {
        private const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        private const val DEFAULT_PROVIDER = "openai"
        private const val DEFAULT_API_KEY = ""
        private const val DEFAULT_CONTEXT_WINDOW = 128000
    }

    @EventListener(ApplicationReadyEvent::class)
    @Transactional
    fun seed() {
        if (repository.count() > 0) {
            return
        }
        val entity = AiModelEntity().apply {
            resourceId = identifierGenerator.nextId()
            order = 0
            isDefault = true
            enabled = true
            labels = mapOf("zh-Hans" to "默认模型", "en" to "Default model")
            connection = AiModelConnection.OpenAiCompatible(
                provider = DEFAULT_PROVIDER,
                baseUrl = DEFAULT_BASE_URL,
                apiKey = DEFAULT_API_KEY,
                modelName = "model-name-here",
            )
            execution = AiModelExecution(contextWindow = DEFAULT_CONTEXT_WINDOW)
            pricing = AiModelPricing()
        }
        repository.save(entity)
        logger.info("Seeded default AI model catalog profile")
    }
}
