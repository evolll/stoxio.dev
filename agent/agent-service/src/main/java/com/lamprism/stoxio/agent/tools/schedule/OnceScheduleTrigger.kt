package com.lamprism.stoxio.agent.tools.schedule

import dev.langchain4j.model.output.structured.Description

/**
 * Fires once at a fixed instant.
 *
 * @author RollW
 */
class OnceScheduleTrigger {

    @field:Description("ISO-8601 instant, e.g. 2026-06-21T13:30:00Z.")
    var fireAt: String = ""
}
