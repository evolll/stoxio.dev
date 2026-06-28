package com.lamprism.stoxio.agent.snapshot

import tools.jackson.databind.JsonNode

/**
 * A valid directive fenced block parsed from an assistant message.
 *
 * @author RollW
 */
data class DirectiveOccurrence(
    val directiveIndex: Int,
    val cardType: String,
    val directive: JsonNode,
    val source: String,
)
