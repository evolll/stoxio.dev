package com.lamprism.stoxio.agent.tools.ask

/**
 * The kind of answer an [AskUserTool.askUser] question expects. Exposed to the model as an enum so the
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
}
