package com.lamprism.stoxio.agent.tools.schedule

import com.fasterxml.jackson.annotation.JsonProperty
import dev.langchain4j.model.output.structured.Description

/**
 * Fires on a cron expression.
 *
 * @author RollW
 */
class CronScheduleTrigger {

    @field:Description("Cron expression, e.g. 0 30 9 * * MON-FRI.")
    var cron: String = ""

    @field:Description("Optional zone id, e.g. Asia/Shanghai. Omit to use the server zone.")
    @field:JsonProperty(required = false)
    var zone: String? = null
}
