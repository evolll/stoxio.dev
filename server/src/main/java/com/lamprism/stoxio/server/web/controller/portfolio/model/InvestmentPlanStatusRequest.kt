package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.portfolio.plan.InvestmentPlanStatus

/**
 * Requested investment plan lifecycle state.
 *
 * @author RollW
 */
data class InvestmentPlanStatusRequest(
    val status: InvestmentPlanStatus,
)
