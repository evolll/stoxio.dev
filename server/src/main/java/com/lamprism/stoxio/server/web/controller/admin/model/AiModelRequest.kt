package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.model.AiModelConfiguration
import com.lamprism.stoxio.agent.model.AiModelConnection
import com.lamprism.stoxio.agent.model.AiModelExecution
import com.lamprism.stoxio.agent.model.AiModelPricing

/**
 * Complete editable configuration for one AI model profile. A null API key preserves the stored key
 * when updating an existing profile.
 *
 * @author RollW
 */
data class AiModelRequest(
    val labels: Map<String, String>,
    val connection: AiModelConnection,
    val execution: AiModelExecution,
    val pricing: AiModelPricing,
    val enabled: Boolean,
) {

    fun toConfiguration(): AiModelConfiguration = AiModelConfiguration(
        labels = labels,
        connection = connection,
        execution = execution,
        pricing = pricing,
        enabled = enabled,
    )
}
