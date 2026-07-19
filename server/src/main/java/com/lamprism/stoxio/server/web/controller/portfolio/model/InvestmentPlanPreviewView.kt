package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.portfolio.plan.InvestmentPlanPreview
import java.time.Instant

/**
 * REST view of one projected investment plan execution time.
 *
 * @author RollW
 */
data class InvestmentPlanPreviewView(
    val scheduledAt: Instant,
) {
    companion object {
        fun from(preview: InvestmentPlanPreview): InvestmentPlanPreviewView {
            return InvestmentPlanPreviewView(preview.scheduledAt)
        }
    }
}
