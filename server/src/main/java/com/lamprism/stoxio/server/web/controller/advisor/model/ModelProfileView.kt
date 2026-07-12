package com.lamprism.stoxio.server.web.controller.advisor.model

import com.lamprism.stoxio.agent.model.AiModelInfo

/**
 * A user-visible model profile with localized labels and its context window.
 *
 * @author RollW
 */
data class ModelProfileView(
    val resourceId: String,
    val order: Int,
    val isDefault: Boolean,
    val labels: Map<String, String>,
    val contextWindow: Int,
) {

    companion object {
        @JvmStatic
        fun from(info: AiModelInfo): ModelProfileView = ModelProfileView(
            resourceId = info.resourceId,
            order = info.order,
            isDefault = info.isDefault,
            labels = info.labels,
            contextWindow = info.contextWindow,
        )
    }
}
