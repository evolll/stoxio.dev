package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.model.AiModelCatalogEntry
import com.lamprism.stoxio.agent.model.AiModelTier

/**
 * @author RollW
 */
data class AiModelView(
    val resourceId: String,
    val slug: String,
    val displayName: String,
    val provider: String,
    val baseUrl: String,
    val modelName: String,
    val tier: AiModelTier,
    val contextWindow: Int,
    val enabled: Boolean,
) {
    companion object {
        @JvmStatic
        fun from(model: AiModelCatalogEntry): AiModelView = AiModelView(
            resourceId = model.resourceId,
            slug = model.slug,
            displayName = model.displayName,
            provider = model.provider,
            baseUrl = model.baseUrl,
            modelName = model.modelName,
            tier = model.tier,
            contextWindow = model.contextWindow,
            enabled = model.enabled,
        )
    }
}
