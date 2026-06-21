package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * Plain assistant or user text.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class TextContentBlock(
    val text: String,
    override val type: ContentBlockType = ContentBlockType.TEXT,
) : ContentBlock
