package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.network.defense.SourceUnblockRequester
import com.lamprism.stoxio.network.health.SourceHealthQuery
import com.lamprism.stoxio.network.http.ExternalHttpChannelQuery
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.AdminChannelInfoView
import com.lamprism.stoxio.server.web.controller.admin.model.AdminSourceHealthView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping

/**
 * Admin endpoints for source health observation and manual recovery.
 *
 * @author RollW
 */
@AdminApi
class AdminSourceHealthController(
    private val sourceHealthAdminQuery: SourceHealthQuery,
    private val sourceDefenseAdminQuery: SourceUnblockRequester,
    private val channelAdminQuery: ExternalHttpChannelQuery,
) {

    @GetMapping("/collection/source-health")
    fun sourceHealth(): HttpResponse<List<AdminSourceHealthView>> =
        HttpResponse.success(sourceHealthAdminQuery.listAll().map { AdminSourceHealthView.from(it) })

    @GetMapping("/collection/channels")
    fun channels(): HttpResponse<List<AdminChannelInfoView>> =
        HttpResponse.success(channelAdminQuery.listAll().map { AdminChannelInfoView.from(it) })

    @PutMapping("/collection/source-health/{scope}/{name}/channels/{channelId}/reset")
    fun reset(
        @PathVariable scope: String,
        @PathVariable name: String,
        @PathVariable channelId: String,
    ): HttpResponse<Unit> {
        sourceHealthAdminQuery.reset(scope, name, channelId)
        return HttpResponse.success(null)
    }

    @PostMapping("/collection/source-health/{scope}/{name}/channels/{channelId}/unblock")
    fun unblock(
        @PathVariable scope: String,
        @PathVariable name: String,
        @PathVariable channelId: String,
    ): HttpResponse<Boolean> {
        val accepted = sourceDefenseAdminQuery.requestUnblock(scope, name, channelId)
        return HttpResponse.success(accepted)
    }
}
