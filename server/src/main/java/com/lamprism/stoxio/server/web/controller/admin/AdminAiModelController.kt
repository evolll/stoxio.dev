package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.agent.model.AiModelCatalog
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.common.http.HttpResponse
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
    private val aiModelCatalog: AiModelCatalog,
) {

    @GetMapping("/models")
    fun list(): HttpResponse<List<AiModelView>> {
        val models = aiModelCatalog.list()
        return HttpResponse.success(models.map { AiModelView.from(it) })
    }

    @GetMapping("/models/{tier}")
    fun get(
        @PathVariable tier: AiModelTier,
    ): HttpResponse<AiModelView> {
        val model = aiModelCatalog.find(tier)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(AiModelView.from(model))
    }

    @PutMapping("/models/{tier}")
    fun update(
        @PathVariable tier: AiModelTier,
        @RequestBody request: AiModelRequest,
    ): HttpResponse<AiModelView> {
        val current = aiModelCatalog.find(tier)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        var model = aiModelCatalog.configure(tier, request.toConfiguration(current))
        val apiKey = request.apiKey
        if (!apiKey.isNullOrBlank()) {
            model = aiModelCatalog.changeApiKey(tier, apiKey)
        }
        return HttpResponse.success(AiModelView.from(model))
    }
}
