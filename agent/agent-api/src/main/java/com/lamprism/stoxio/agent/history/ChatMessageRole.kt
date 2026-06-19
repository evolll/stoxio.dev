package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonValue

/**
 * Who authored a chat message. Persisted by [name] via JPA `@Enumerated(EnumType.STRING)`.
 *
 * Serializes as the lowercase form of its name ("user", "assistant") so the JSON returned to the
 * frontend matches the existing TypeScript discriminated union. Jackson's default would emit the
 * uppercase enum name, which would break the frontend types.
 *
 * @author RollW
 */
enum class ChatMessageRole(
    @JsonValue val value: String,
) {
    USER("user"),
    ASSISTANT("assistant"),
    ;
}
