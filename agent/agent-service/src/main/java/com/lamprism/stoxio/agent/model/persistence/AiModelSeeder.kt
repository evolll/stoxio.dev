package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.common.id.IdentifierGenerator
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Seeds the model catalog with one row per [AiModelTier] if the tier row is absent. Idempotent: skips
 * any tier that already has a catalog entry, so a manually seeded or migrated catalog is never
 * overwritten.
 *
 * Uses hardcoded defaults for the connection details (OpenAI endpoint, empty API key). Operators
 * customize each tier's backing model via the operations console after the first start.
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
        for (tier in AiModelTier.entries) {
            if (repository.findByTier(tier).isPresent) {
                continue
            }
            val entity = AiModelEntity().apply {
                resourceId = identifierGenerator.nextId()
                slug = "default-${tier.name.lowercase()}"
                displayName = tier.name.lowercase().replaceFirstChar { it.uppercase() }
                provider = DEFAULT_PROVIDER
                baseUrl = DEFAULT_BASE_URL
                apiKey = DEFAULT_API_KEY
                modelName = "gpt-4o-mini"
                this.tier = tier
                contextWindow = DEFAULT_CONTEXT_WINDOW
                enabled = tier == AiModelTier.FREE
            }
            repository.save(entity)
            logger.info("Seeded AI model catalog row for tier {}", tier)
        }
    }
}
