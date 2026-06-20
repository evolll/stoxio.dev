package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.model.persistence.AiModelEntity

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
        fun from(entity: AiModelEntity): AiModelView = AiModelView(
            resourceId = entity.resourceId,
            slug = entity.slug,
            displayName = entity.displayName,
            provider = entity.provider,
            baseUrl = entity.baseUrl,
            modelName = entity.modelName,
            tier = entity.tier,
            contextWindow = entity.contextWindow,
            enabled = entity.enabled,
        )
    }
}
