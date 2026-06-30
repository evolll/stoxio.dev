package com.lamprism.stoxio.agent.tools.ask

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * One user answer returned as the user_ask tool result.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
class AskAnswer {

    var questionId: String = ""

    var selectedLabels: List<String> = emptyList()

    var text: String? = null
}
