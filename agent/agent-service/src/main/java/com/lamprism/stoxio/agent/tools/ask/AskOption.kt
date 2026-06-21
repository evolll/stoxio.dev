package com.lamprism.stoxio.agent.tools.ask

import dev.langchain4j.model.output.structured.Description

/**
 * One choice presented to the user by [AskUserTool.askUser]. The model fills these in; langchain4j
 * reflects the [Description] annotations into the tool's JSON schema, so the parameter is strongly
 * typed and the model never has to hand-write raw JSON.
 *
 * Field descriptions use langchain4j's @Description (its @Target allows FIELD), not @P, which only
 * applies to method parameters. The use-site target must be `field:` because langchain4j reads the
 * declared field's annotation (via getDeclaredFields), not the Kotlin-generated getter.
 *
 * @author RollW
 */
class AskOption {

    @field:Description("the choice text shown to the user")
    var label: String = ""

    @field:Description("an optional one-line explanation or consequence of this choice")
    var description: String? = null
}
