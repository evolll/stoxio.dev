package com.lamprism.stoxio.agent.tools.ask

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonValue

/**
 * The kind of answer an [AskUserTool] question expects. Exposed to the model as an enum so the
 * JSON schema constrains it to exactly these values.
 *
 * @author RollW
 */
enum class AskInputType {

    /**
     * The user picks exactly one option.
     */
    SINGLE,

    /**
     * The user may pick several options.
     */
    MULTI,

    /**
     * The user writes a free-form answer.
     */
    TEXT,

    ;

    @JsonValue
    fun jsonValue(): String = name

    companion object {

        @JsonCreator
        @JvmStatic
        fun of(value: String): AskInputType {
            val normalized = value.trim().uppercase()
            return entries.firstOrNull { it.name == normalized } ?: SINGLE
        }
    }
}
