package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.service.SystemOperationsFacade
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.OverviewView
import org.springframework.web.bind.annotation.GetMapping

/**
 * Admin dashboard endpoint reporting aggregate counts across the system.
 *
 * @author RollW
 */
@AdminApi
class AdminOverviewController(
    private val systemOperations: SystemOperationsFacade,
) {

    /**
     * Returns the aggregate counts for the dashboard.
     */
    @GetMapping("/overview")
    fun overview(): HttpResponse<OverviewView> {
        val meta = systemOperations.overview()
        return HttpResponse.success(
            OverviewView(
                userCount = meta.userCount,
                holdingCount = meta.holdingCount,
                conversationCount = meta.conversationCount,
                quoteCount = meta.quoteCount,
                newsCount = meta.newsCount,
            )
        )
    }
}
