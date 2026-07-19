package com.lamprism.stoxio.portfolio.plan

import java.time.Instant

/**
 * One read-only projected execution time for a plan rule.
 *
 * @author RollW
 */
data class InvestmentPlanPreview(
    val scheduledAt: Instant,
)
