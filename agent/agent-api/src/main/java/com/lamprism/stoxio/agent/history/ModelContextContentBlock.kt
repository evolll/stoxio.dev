package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * Model-only context stored with a message for exact replay, but filtered from user-facing views.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ModelContextContentBlock(
    val text: String,
    override val type: ContentBlockType = ContentBlockType.MODEL_CONTEXT,
) : ContentBlock
