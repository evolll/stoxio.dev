package com.lamprism.stoxio.portfolio.plan.persistence

import java.math.BigDecimal
import java.time.Instant

data class InvestmentPlanExecutionSummary(
    val latestScheduledAt: Instant?,
    val investedAmount: BigDecimal,
) {
    companion object {
        val EMPTY = InvestmentPlanExecutionSummary(null, BigDecimal.ZERO)
    }
}
