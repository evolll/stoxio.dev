package com.lamprism.stoxio.agent.tools.schedule

import com.fasterxml.jackson.annotation.JsonInclude
import dev.langchain4j.model.output.structured.Description

/**
 * One-of wrapper for the condition that makes a scheduled task fire.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
class ScheduleTaskTrigger {

    @field:Description("Use for a one-time task.")
    var once: OnceScheduleTrigger? = null

    @field:Description("Use for a recurring cron task.")
    var cron: CronScheduleTrigger? = null

    @field:Description("Use for a fixed-interval recurring task.")
    var interval: IntervalScheduleTrigger? = null

    @field:Description("Use for a price-crossing alert.")
    var priceAlert: PriceAlertScheduleTrigger? = null

    @field:Description("Use for a threshold alert over a published instrument metric such as daily change, realized volatility, or RSI.")
    var instrumentMetricAlert: InstrumentMetricAlertScheduleTrigger? = null

    @field:Description("Use for a threshold alert over the current user's portfolio risk metrics.")
    var portfolioRiskAlert: PortfolioRiskAlertScheduleTrigger? = null
}
