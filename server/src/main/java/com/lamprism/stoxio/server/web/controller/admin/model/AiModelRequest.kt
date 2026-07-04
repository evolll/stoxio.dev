package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.model.AiModelCatalogEntry
import com.lamprism.stoxio.agent.model.AiModelConfiguration

/**
 * @author RollW
 */
data class AiModelRequest(
    val slug: String?,
    val displayName: String?,
    val provider: String?,
    val baseUrl: String?,
    val apiKey: String?,
    val modelName: String?,
    val contextWindow: Int?,
    val enabled: Boolean?,
) {
    fun toConfiguration(current: AiModelCatalogEntry): AiModelConfiguration = AiModelConfiguration(
        slug = slug ?: current.slug,
        displayName = displayName ?: current.displayName,
        provider = provider ?: current.provider,
        baseUrl = baseUrl ?: current.baseUrl,
        modelName = modelName ?: current.modelName,
        contextWindow = contextWindow ?: current.contextWindow,
        enabled = enabled ?: current.enabled,
    )
}
