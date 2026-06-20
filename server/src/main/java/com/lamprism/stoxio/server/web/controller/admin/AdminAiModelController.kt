package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.model.persistence.AiModelEntity
import com.lamprism.stoxio.agent.model.persistence.AiModelRepository
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.AiModelRequest
import com.lamprism.stoxio.server.web.controller.admin.model.AiModelView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import tech.rollw.common.web.CommonErrorCode

/**
 * Admin management of the AI model catalog. Lists every tier row and lets the admin edit the backing
 * model's connection details per tier.
 *
 * @author RollW
 */
@AdminApi
class AdminAiModelController(
    private val repository: AiModelRepository,
    private val identifierGenerator: IdentifierGenerator,
) {

    @GetMapping("/admin/models")
    fun list(): HttpResponse<List<AiModelView>> {
        val models = repository.findAllSorted()
        return HttpResponse.success(models.map { AiModelView.from(it) })
    }

    @GetMapping("/admin/models/{tier}")
    fun get(
        @PathVariable tier: AiModelTier,
    ): HttpResponse<AiModelView> {
        val entity = repository.findByTier(tier).orElse(null)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(AiModelView.from(entity))
    }

    @PutMapping("/admin/models/{tier}")
    fun update(
        @PathVariable tier: AiModelTier,
        @RequestBody request: AiModelRequest,
    ): HttpResponse<AiModelView> {
        val entity = repository.findByTier(tier)
            .orElseGet {
                AiModelEntity().apply {
                    resourceId = identifierGenerator.nextId()
                    this.tier = tier
                }
            }
        apply(entity, request)
        return HttpResponse.success(AiModelView.from(repository.save(entity)))
    }

    private fun apply(entity: AiModelEntity, request: AiModelRequest) {
        request.slug?.let { entity.slug = it }
        request.displayName?.let { entity.displayName = it }
        request.provider?.let { entity.provider = it }
        request.baseUrl?.let { entity.baseUrl = it }
        request.apiKey?.let { entity.apiKey = it }
        request.modelName?.let { entity.modelName = it }
        request.contextWindow?.let { entity.contextWindow = it }
        request.enabled?.let { entity.enabled = it }
    }
}
