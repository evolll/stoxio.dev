package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonValue

/**
 * The kind of a [ContentBlock].
 *
 * Serialized as the lowercase form of its name so stored chat content keeps the literal values the
 * existing data expects. User-facing views filter model-only block types before returning content to
 * the frontend.
 *
 * @author RollW
 */
enum class ContentBlockType(
    @JsonValue val value: String,
) {

    TEXT("text"),
    THINKING("thinking"),
    TOOL_CALL("tool_call"),
    TOOL_RESULT("tool_result"),
    MODEL_CONTEXT("model_context"),
    ;

    companion object {

        @JsonCreator
        @JvmStatic
        fun fromValue(raw: String?): ContentBlockType? =
            entries.firstOrNull { it.value == raw }
    }
}
