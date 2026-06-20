package com.lamprism.stoxio.agent.model.service

import com.lamprism.stoxio.agent.model.AiModelInfo
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.model.ModelConnection
import com.lamprism.stoxio.agent.model.persistence.AiModelEntity
import com.lamprism.stoxio.agent.model.persistence.AiModelRepository
import org.springframework.stereotype.Service

/**
 * @author RollW
 */
@Service
class AiModelProviderImpl(
    private val repository: AiModelRepository,
) : AiModelProvider {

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

    private fun AiModelEntity.toInfo(): AiModelInfo = AiModelInfo(
        resourceId = resourceId,
        tier = tier,
        contextWindow = contextWindow,
    )
}
