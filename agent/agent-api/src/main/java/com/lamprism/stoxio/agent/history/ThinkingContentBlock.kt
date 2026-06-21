package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * Model reasoning content when the provider exposes it.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ThinkingContentBlock(
    val text: String,
    override val type: ContentBlockType = ContentBlockType.THINKING,
) : ContentBlock
