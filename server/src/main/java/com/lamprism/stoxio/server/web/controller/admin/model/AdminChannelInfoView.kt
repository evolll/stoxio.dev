package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.network.http.ExternalHttpChannelInfo

/**
 * Admin view for one configured outbound HTTP channel.
 *
 * @author RollW
 */
data class AdminChannelInfoView(
    val id: String,
    val direct: Boolean,
    val scheme: String?,
    val host: String?,
    val port: Int?,
    val hasCredentials: Boolean,
) {

    companion object {

        @JvmStatic
        fun from(info: ExternalHttpChannelInfo): AdminChannelInfoView =
            AdminChannelInfoView(
                id = info.id,
                direct = info.direct,
                scheme = info.scheme,
                host = info.host,
                port = info.port,
                hasCredentials = info.hasCredentials,
            )
    }
}
