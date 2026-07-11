package com.lamprism.stoxio.agent.tools.schedule

import com.lamprism.stoxio.agent.schedule.TaskComparator
import com.lamprism.stoxio.agent.schedule.TaskEventMetric
import dev.langchain4j.model.output.structured.Description

/**
 * A threshold alert over the current user's published portfolio risk metrics.
 *
 * @author RollW
 */
class PortfolioRiskAlertScheduleTrigger {

    @field:Description("One portfolio metric: PORTFOLIO_CONCENTRATION_PERCENT, PORTFOLIO_MAX_DRAWDOWN_PERCENT, or PORTFOLIO_ANNUALIZED_VOLATILITY_PERCENT.")
    var metric: TaskEventMetric? = null

    @field:Description("GTE means the metric is at or above threshold; LTE means at or below threshold.")
    var comparator: TaskComparator? = null

    @field:Description("Threshold in percentage points.")
    var threshold: Double? = null
}
