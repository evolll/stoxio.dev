package com.lamprism.stoxio.portfolio.plan.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * System resource kind for investment plan executions.
 *
 * @author RollW
 */
object InvestmentPlanExecutionResourceKind : SystemResourceKind {
    override fun getName(): String = "investment_plan_execution"

    override fun getAliases(): List<String> = emptyList()
}
