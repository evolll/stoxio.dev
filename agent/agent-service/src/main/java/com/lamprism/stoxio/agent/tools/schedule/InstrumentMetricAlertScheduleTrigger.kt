package com.lamprism.stoxio.agent.tools.schedule

import com.lamprism.stoxio.agent.schedule.TaskComparator
import com.lamprism.stoxio.agent.schedule.TaskEventMetric
import dev.langchain4j.model.output.structured.Description

/**
 * A threshold alert over one published numeric instrument metric.
 *
 * @author RollW
 */
class InstrumentMetricAlertScheduleTrigger {

    @field:Description("Canonical instrument id, e.g. STOCK.CN.600519.")
    var instrumentId: String = ""

    @field:Description("The published instrument metric to observe.")
    var metric: TaskEventMetric? = null

    @field:Description("GTE means the metric is at or above threshold; LTE means at or below threshold.")
    var comparator: TaskComparator? = null

    @field:Description("Threshold in the metric's native unit: price currency, percentage points, or RSI points.")
    var threshold: Double? = null
}
