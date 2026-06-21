package com.lamprism.stoxio.agent.tools.ask

import com.fasterxml.jackson.annotation.JsonProperty
import dev.langchain4j.model.output.structured.Description

/**
 * One question in an askUser batch.
 *
 * @author RollW
 */
class AskQuestion {

    @field:Description("Stable id for this question, e.g. time-horizon or risk-tolerance.")
    var id: String = ""

    @field:Description("The question shown to the user.")
    var question: String = ""

    @field:Description("SINGLE for one option, MULTI for several options, TEXT for a free-form answer.")
    var inputType: AskInputType = AskInputType.SINGLE

    @field:Description("Choices for SINGLE or MULTI questions. Leave empty for TEXT.")
    @field:JsonProperty(required = false)
    var options: List<AskOption> = emptyList()

    @field:Description("Whether SINGLE or MULTI also accepts a custom free-form answer.")
    @field:JsonProperty(required = false)
    var allowCustom: Boolean = false

    @field:Description("Placeholder shown for a TEXT or custom answer.")
    @field:JsonProperty(required = false)
    var placeholder: String? = null
}
