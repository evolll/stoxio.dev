package com.lamprism.stoxio.agent.snapshot

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonValue

/**
 * Storage mode for directive snapshot payloads.
 *
 * @author RollW
 */
enum class DirectiveSnapshotPayloadMode {
    AS_OF,
    PORTFOLIO,

    ;

    @JsonValue
    fun jsonValue(): String = name

    companion object {

        @JsonCreator
        @JvmStatic
        fun of(value: String): DirectiveSnapshotPayloadMode {
            val normalized = value.trim()
                .uppercase()
                .replace('-', '_')
                .replace(' ', '_')
            return entries.firstOrNull { it.name == normalized }
                ?: throw IllegalArgumentException("Unknown directive snapshot payload mode: $value")
        }
    }
}
