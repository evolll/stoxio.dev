package com.lamprism.stoxio.server.web.controller.advisor.model

import com.lamprism.stoxio.agent.model.AiModelInfo

/**
 * A user-visible model tier: the stable resource id, the tier name, and the context window. Only the
 * tier is shown to users; the backing model's provider, API key, and model name stay in the admin
 * layer.
 *
 * @author RollW
 */
data class ModelTierView(
    val resourceId: String,
    val tier: String,
    val contextWindow: Int,
) {
    companion object {
        @JvmStatic
        fun from(info: AiModelInfo): ModelTierView = ModelTierView(
            resourceId = info.resourceId,
            tier = info.tier.name,
            contextWindow = info.contextWindow,
        )
    }
}
