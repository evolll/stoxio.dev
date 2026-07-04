package com.lamprism.stoxio.agent.model.service

import com.lamprism.stoxio.agent.model.AiModelCatalog
import com.lamprism.stoxio.agent.model.AiModelCatalogEntry
import com.lamprism.stoxio.agent.model.AiModelConfiguration
import com.lamprism.stoxio.agent.model.AiModelInfo
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.model.ModelConnection
import com.lamprism.stoxio.agent.model.persistence.AiModelEntity
import com.lamprism.stoxio.agent.model.persistence.AiModelRepository
import com.lamprism.stoxio.common.id.IdentifierGenerator
import org.springframework.stereotype.Service

/**
 * @author RollW
 */
@Service
class AiModelProviderImpl(
    private val repository: AiModelRepository,
    private val identifierGenerator: IdentifierGenerator,
) : AiModelProvider, AiModelCatalog {

    override fun listEnabled(): List<AiModelInfo> =
        repository.findEnabled().map { it.toInfo() }

    override fun listForTier(tier: AiModelTier): AiModelInfo? =
        repository.findByTier(tier)
            .filter { it.enabled }
            .map { it.toInfo() }
            .orElse(null)

    override fun resolve(tier: AiModelTier): ModelConnection? {
        val entity = repository.findByTier(tier)
            .filter { it.enabled }
            .orElse(null)
            ?: return null
        return ModelConnection(
            baseUrl = entity.baseUrl,
            apiKey = entity.apiKey,
            modelName = entity.modelName,
        )
    }

    override fun list(): List<AiModelCatalogEntry> =
        repository.findAllSorted().map { it.toCatalogEntry() }

    override fun find(tier: AiModelTier): AiModelCatalogEntry? =
        repository.findByTier(tier)
            .map { it.toCatalogEntry() }
            .orElse(null)

    override fun configure(tier: AiModelTier, configuration: AiModelConfiguration): AiModelCatalogEntry {
        val entity = modelForTier(tier)
        apply(entity, configuration)
        return repository.save(entity).toCatalogEntry()
    }

    override fun changeApiKey(tier: AiModelTier, apiKey: String): AiModelCatalogEntry {
        val entity = modelForTier(tier)
        entity.apiKey = apiKey
        return repository.save(entity).toCatalogEntry()
    }

    private fun modelForTier(tier: AiModelTier): AiModelEntity {
        return repository.findByTier(tier)
            .orElseGet {
                AiModelEntity().apply {
                    resourceId = identifierGenerator.nextId()
                    this.tier = tier
                }
            }
    }

    private fun apply(entity: AiModelEntity, configuration: AiModelConfiguration) {
        entity.slug = configuration.slug
        entity.displayName = configuration.displayName
        entity.provider = configuration.provider
        entity.baseUrl = configuration.baseUrl
        entity.modelName = configuration.modelName
        entity.contextWindow = configuration.contextWindow
        entity.enabled = configuration.enabled
    }

    private fun AiModelEntity.toInfo(): AiModelInfo = AiModelInfo(
        resourceId = resourceId,
        tier = tier,
        contextWindow = contextWindow,
    )

    private fun AiModelEntity.toCatalogEntry(): AiModelCatalogEntry = AiModelCatalogEntry(
        resourceId = resourceId,
        slug = slug,
        displayName = displayName,
        provider = provider,
        baseUrl = baseUrl,
        modelName = modelName,
        tier = tier,
        contextWindow = contextWindow,
        enabled = enabled,
    )
}
