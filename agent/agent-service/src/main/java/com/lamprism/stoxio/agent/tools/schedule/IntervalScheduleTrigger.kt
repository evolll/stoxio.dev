package com.lamprism.stoxio.agent.tools.schedule

import dev.langchain4j.model.output.structured.Description

/**
 * Fires repeatedly at a fixed interval.
 *
 * @author RollW
 */
class IntervalScheduleTrigger {

    @field:Description("Positive interval in seconds.")
    var intervalSeconds: Long? = null
}
