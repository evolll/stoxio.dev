package com.lamprism.stoxio.agent.model.service

import com.lamprism.stoxio.agent.model.AiModelCatalog
import com.lamprism.stoxio.agent.model.AiModelCatalogEntry
import com.lamprism.stoxio.agent.model.AiModelConfiguration
import com.lamprism.stoxio.agent.model.AiModelConnection
import com.lamprism.stoxio.agent.model.AiModelConnectionInfo
import com.lamprism.stoxio.agent.model.AiModelExecution
import com.lamprism.stoxio.agent.model.AiModelInfo
import com.lamprism.stoxio.agent.model.AiModelPricing
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import com.lamprism.stoxio.agent.model.persistence.AiModelEntity
import com.lamprism.stoxio.agent.model.persistence.AiModelRepository
import com.lamprism.stoxio.common.id.IdentifierGenerator
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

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

    override fun defaultEnabled(): AiModelInfo? = repository.findDefaultEnabled()
        .map { it.toInfo() }
        .orElse(null)

    override fun requireEnabled(resourceId: String): AiModelInfo =
        repository.findByResourceId(resourceId)
            .filter { it.enabled }
            .orElse(null)
            ?.toInfo()
            ?: throw IllegalArgumentException("AI model '$resourceId' is not available.")

    override fun resolve(resourceId: String): AiModelRuntimeConfiguration? =
        repository.findByResourceId(resourceId)
            .filter { it.enabled }
            .map { AiModelRuntimeConfiguration(it.connection, it.execution, it.pricing) }
            .orElse(null)

    override fun list(): List<AiModelCatalogEntry> =
        repository.findAllSorted().map { it.toCatalogEntry() }

    override fun find(resourceId: String): AiModelCatalogEntry? =
        repository.findByResourceId(resourceId)
            .map { it.toCatalogEntry() }
            .orElse(null)

    @Transactional
    override fun create(configuration: AiModelConfiguration): AiModelCatalogEntry {
        validate(configuration)
        val entity = AiModelEntity().apply {
            resourceId = identifierGenerator.nextId()
            order = repository.findAllSorted().size
            enabled = false
            isDefault = false
        }
        apply(entity, configuration)
        entity.enabled = false
        return repository.save(entity).toCatalogEntry()
    }

    @Transactional
    override fun update(resourceId: String, configuration: AiModelConfiguration): AiModelCatalogEntry {
        validate(configuration)
        val entity = model(resourceId)
        if (!configuration.enabled && entity.isDefault) {
            throw IllegalStateException("The default AI model must be reassigned before disabling it.")
        }
        apply(entity, configuration)
        return repository.save(entity).toCatalogEntry()
    }

    @Transactional
    override fun setDefault(resourceId: String): AiModelCatalogEntry {
        val target = model(resourceId)
        if (!target.enabled) {
            throw IllegalStateException("A disabled AI model cannot be the default.")
        }
        val models = repository.findAllSorted()
        models.forEach { it.isDefault = it.resourceId == resourceId }
        repository.saveAll(models)
        return target.toCatalogEntry()
    }

    @Transactional
    override fun setEnabled(resourceId: String, enabled: Boolean): AiModelCatalogEntry {
        val entity = model(resourceId)
        if (!enabled && entity.isDefault) {
            throw IllegalStateException("The default AI model must be reassigned before disabling it.")
        }
        entity.enabled = enabled
        return repository.save(entity).toCatalogEntry()
    }

    @Transactional
    override fun reorder(resourceIds: List<String>): List<AiModelCatalogEntry> {
        val models = repository.findAllSorted()
        validateOrder(resourceIds, models)
        val modelsById = models.associateBy { it.resourceId }
        val orderedModels = resourceIds.map { modelsById.getValue(it) }
        val temporaryOffset = models.maxOfOrNull { it.order }?.plus(models.size + 1) ?: 0
        orderedModels.forEachIndexed { index, entity -> entity.order = temporaryOffset + index }
        repository.saveAllAndFlush(orderedModels)
        orderedModels.forEachIndexed { index, entity -> entity.order = index }
        return repository.saveAllAndFlush(orderedModels).map { it.toCatalogEntry() }
    }

    private fun model(resourceId: String): AiModelEntity = repository.findByResourceId(resourceId)
        .orElseThrow { NoSuchElementException("AI model '$resourceId' was not found.") }

    private fun apply(entity: AiModelEntity, configuration: AiModelConfiguration) {
        entity.labels = configuration.labels.toMap()
        entity.connection = normalizedConnection(configuration.connection, entity.connection)
        entity.execution = AiModelExecution(
            contextWindow = configuration.execution.contextWindow,
            maximumOutputTokens = configuration.execution.maximumOutputTokens,
            reasoningEffort = configuration.execution.reasoningEffort?.trim()?.ifEmpty { null },
        )
        entity.pricing = AiModelPricing(
            inputCreditMicrosPer1k = configuration.pricing.inputCreditMicrosPer1k,
            outputCreditMicrosPer1k = configuration.pricing.outputCreditMicrosPer1k,
        )
        entity.enabled = configuration.enabled
    }

    private fun validate(configuration: AiModelConfiguration) {
        val connection = configuration.connection
        if (configuration.labels.keys != REQUIRED_LABEL_LOCALES || configuration.labels.values.any { it.isBlank() }) {
            throw IllegalArgumentException("AI model labels must contain non-empty zh-Hans and en values.")
        }
        if (connection.provider.isBlank()) {
            throw IllegalArgumentException("AI model provider is required.")
        }
        if (connection.modelName.isBlank()) {
            throw IllegalArgumentException("AI model name is required.")
        }
        if (connection is AiModelConnection.OpenAiCompatible && connection.baseUrl.isBlank()) {
            throw IllegalArgumentException("AI model base URL is required.")
        }
        if (configuration.execution.contextWindow <= 0) {
            throw IllegalArgumentException("AI model context window must be positive.")
        }
        if (configuration.execution.maximumOutputTokens <= 0 ||
            configuration.execution.maximumOutputTokens >= configuration.execution.contextWindow) {
            throw IllegalArgumentException("AI model maximum output tokens must be within its context window.")
        }
        if (configuration.pricing.inputCreditMicrosPer1k < 0 ||
            configuration.pricing.outputCreditMicrosPer1k < 0) {
            throw IllegalArgumentException("AI model pricing cannot be negative.")
        }
    }

    private fun validateOrder(resourceIds: List<String>, models: List<AiModelEntity>) {
        if (resourceIds.size != models.size || resourceIds.toSet().size != resourceIds.size) {
            throw IllegalArgumentException("AI model order must contain every model exactly once.")
        }
        val expectedIds = models.map { it.resourceId }.toSet()
        if (resourceIds.toSet() != expectedIds) {
            throw IllegalArgumentException("AI model order must contain every model exactly once.")
        }
    }

    private fun AiModelEntity.toInfo(): AiModelInfo = AiModelInfo(
        resourceId = resourceId,
        order = order,
        isDefault = isDefault,
        labels = labels,
        contextWindow = execution.contextWindow,
    )

    private fun AiModelEntity.toCatalogEntry(): AiModelCatalogEntry = AiModelCatalogEntry(
        resourceId = resourceId,
        order = order,
        isDefault = isDefault,
        enabled = enabled,
        labels = labels,
        connection = AiModelConnectionInfo.from(connection),
        execution = execution,
        pricing = pricing,
    )

    private fun normalizedConnection(
        requested: AiModelConnection,
        existing: AiModelConnection,
    ): AiModelConnection {
        return when (requested) {
            is AiModelConnection.OpenAiCompatible -> requested.copy(
                provider = requested.provider.trim(),
                baseUrl = requested.baseUrl.trim(),
                apiKey = requested.apiKey ?: existing.apiKey(),
                modelName = requested.modelName.trim(),
            )

            is AiModelConnection.Mock -> requested.copy(
                provider = AiModelConnection.Mock.PROVIDER_NAME,
                modelName = requested.modelName.trim(),
            )
        }
    }

    private fun AiModelConnection.apiKey(): String? {
        return (this as? AiModelConnection.OpenAiCompatible)?.apiKey
    }

    companion object {
        private val REQUIRED_LABEL_LOCALES = setOf("zh-Hans", "en")
    }
}
