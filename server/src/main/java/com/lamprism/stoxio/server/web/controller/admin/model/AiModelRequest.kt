package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.model.AiModelTier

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
    val tier: AiModelTier,
    val contextWindow: Int?,
    val enabled: Boolean?,
)
