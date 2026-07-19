package com.lamprism.stoxio.portfolio.plan.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * System resource kind for investment plans.
 *
 * @author RollW
 */
object InvestmentPlanResourceKind : SystemResourceKind {
    override fun getName(): String = "investment_plan"

    override fun getAliases(): List<String> = emptyList()
}
