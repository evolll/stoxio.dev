package com.lamprism.stoxio.agent.snapshot

/**
 * A valid directive fenced block parsed from an assistant message.
 *
 * @author RollW
 */
data class DirectiveOccurrence(
    val directiveIndex: Int,
    val cardType: String,
    val source: String,
)
