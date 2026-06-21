package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.push.notification.AnnouncementVisibility

/**
 * Payload for updating an announcement's visibility.
 *
 * @author RollW
 */
data class VisibilityRequest(
    val visibility: AnnouncementVisibility,
)
