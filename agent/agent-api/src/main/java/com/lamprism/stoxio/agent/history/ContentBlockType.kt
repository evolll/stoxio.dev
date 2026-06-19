package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonValue

/**
 * The kind of a [ContentBlock].
 *
 * Serialized as the lowercase form of its name ("text", "thinking", "tool_call", "tool_result") so
 * the JSON stored in the chat content column and the JSON returned to the frontend keep the literal
 * values the existing data and the frontend already expect. Jackson's default would emit the
 * uppercase enum name, which would break both stored rows and the TypeScript discriminated union.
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
    ;

    companion object {

        @JsonCreator
        @JvmStatic
        fun fromValue(raw: String?): ContentBlockType? =
            entries.firstOrNull { it.value == raw }
    }
}
