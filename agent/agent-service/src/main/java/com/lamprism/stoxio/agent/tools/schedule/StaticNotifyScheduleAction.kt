package com.lamprism.stoxio.agent.tools.schedule

import com.fasterxml.jackson.annotation.JsonProperty
import dev.langchain4j.model.output.structured.Description

/**
 * Pushes pre-written notification text without running the model.
 *
 * @author RollW
 */
class StaticNotifyScheduleAction {

    @field:Description("Notification body to deliver when the task fires.")
    var body: String = ""

    @field:Description("Optional notification title. Omit to reuse the task title.")
    @field:JsonProperty(required = false)
    var title: String? = null

    @field:Description("Optional deep link target, usually an instrument id.")
    @field:JsonProperty(required = false)
    var link: String? = null
}
