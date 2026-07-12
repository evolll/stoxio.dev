package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.model.AiModelCatalogEntry
import com.lamprism.stoxio.agent.model.AiModelConnectionInfo
import com.lamprism.stoxio.agent.model.AiModelExecution
import com.lamprism.stoxio.agent.model.AiModelPricing

/**
 * Non-secret administrative view of one configured AI model profile.
 *
 * @author RollW
 */
data class AiModelView(
    val resourceId: String,
    val order: Int,
    val isDefault: Boolean,
    val enabled: Boolean,
    val labels: Map<String, String>,
    val connection: AiModelConnectionInfo,
    val execution: AiModelExecution,
    val pricing: AiModelPricing,
) {

    companion object {
        @JvmStatic
        fun from(model: AiModelCatalogEntry): AiModelView = AiModelView(
            resourceId = model.resourceId,
            order = model.order,
            isDefault = model.isDefault,
            enabled = model.enabled,
            labels = model.labels,
            connection = model.connection,
            execution = model.execution,
            pricing = model.pricing,
        )
    }
}
