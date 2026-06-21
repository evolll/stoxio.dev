package com.lamprism.stoxio.agent.tools.schedule

import com.lamprism.stoxio.agent.schedule.TaskComparator
import dev.langchain4j.model.output.structured.Description

/**
 * Fires when an instrument's refreshed quote crosses a threshold.
 *
 * @author RollW
 */
class PriceAlertScheduleTrigger {

    @field:Description("Canonical instrument id, e.g. STOCK.CN.600519.")
    var instrumentId: String = ""

    @field:Description("GTE means price >= threshold, LTE means price <= threshold.")
    var comparator: TaskComparator? = null

    @field:Description("Price threshold in the instrument's native currency units.")
    var threshold: Double? = null
}
