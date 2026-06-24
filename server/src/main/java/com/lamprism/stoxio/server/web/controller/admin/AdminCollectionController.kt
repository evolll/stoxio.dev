package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.service.AdminService
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.CollectionStatusView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping

/**
 * Admin endpoints for market data collection: a freshness view and a manual trigger.
 *
 * @author RollW
 */
@AdminApi
class AdminCollectionController(
    private val adminService: AdminService,
) {

    /**
     * Returns how fresh the stored quote, news and macro data is.
     */
    @GetMapping("/collection/status")
    fun status(): HttpResponse<CollectionStatusView> {
        val status = adminService.collectionStatus()
        return HttpResponse.success(
            CollectionStatusView(
                lastQuoteTime = status.lastQuoteTime,
                lastNewsTime = status.lastNewsTime,
                lastMacroTime = status.lastMacroTime,
            )
        )
    }

    /**
     * Runs the quote, news and macro collectors once.
     */
    @PostMapping("/collection/trigger")
    fun trigger(): HttpResponse<Unit> {
        adminService.triggerCollection()
        return HttpResponse.success(null)
    }
}
