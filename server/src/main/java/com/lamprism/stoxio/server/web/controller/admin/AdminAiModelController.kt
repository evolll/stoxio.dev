package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.agent.model.AiModelCatalog
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.AiModelEnabledRequest
import com.lamprism.stoxio.server.web.controller.admin.model.AiModelOrderRequest
import com.lamprism.stoxio.server.web.controller.admin.model.AiModelRequest
import com.lamprism.stoxio.server.web.controller.admin.model.AiModelView
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import tech.rollw.common.web.CommonErrorCode

/**
 * Admin management of the dynamic AI model catalog.
 *
 * @author RollW
 */
@AdminApi
class AdminAiModelController(
    private val aiModelCatalog: AiModelCatalog,
) {

    @GetMapping("/models")
    fun list(): HttpResponse<List<AiModelView>> =
        HttpResponse.success(aiModelCatalog.list().map { AiModelView.from(it) })

    @PostMapping("/models")
    fun create(@RequestBody request: AiModelRequest): HttpResponse<AiModelView> =
        HttpResponse.success(AiModelView.from(aiModelCatalog.create(request.toConfiguration())))

    @GetMapping("/models/{modelResourceId}")
    fun get(@PathVariable modelResourceId: String): HttpResponse<AiModelView> {
        val model = aiModelCatalog.find(modelResourceId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(AiModelView.from(model))
    }

    @PutMapping("/models/{modelResourceId}")
    fun update(
        @PathVariable modelResourceId: String,
        @RequestBody request: AiModelRequest,
    ): HttpResponse<AiModelView> {
        if (aiModelCatalog.find(modelResourceId) == null) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        return HttpResponse.success(AiModelView.from(aiModelCatalog.update(modelResourceId, request.toConfiguration())))
    }

    @PutMapping("/models/{modelResourceId}/enabled")
    fun setEnabled(
        @PathVariable modelResourceId: String,
        @RequestBody request: AiModelEnabledRequest,
    ): HttpResponse<AiModelView> {
        if (aiModelCatalog.find(modelResourceId) == null) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        return HttpResponse.success(AiModelView.from(aiModelCatalog.setEnabled(modelResourceId, request.enabled)))
    }

    @PutMapping("/models/{modelResourceId}/default")
    fun setDefault(@PathVariable modelResourceId: String): HttpResponse<AiModelView> {
        if (aiModelCatalog.find(modelResourceId) == null) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        return HttpResponse.success(AiModelView.from(aiModelCatalog.setDefault(modelResourceId)))
    }

    @PutMapping("/models/order")
    fun reorder(@RequestBody request: AiModelOrderRequest): HttpResponse<List<AiModelView>> =
        HttpResponse.success(aiModelCatalog.reorder(request.resourceIds).map { AiModelView.from(it) })

    @DeleteMapping("/models/{modelResourceId}")
    fun disable(@PathVariable modelResourceId: String): HttpResponse<AiModelView> {
        if (aiModelCatalog.find(modelResourceId) == null) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        return HttpResponse.success(AiModelView.from(aiModelCatalog.setEnabled(modelResourceId, false)))
    }
}
