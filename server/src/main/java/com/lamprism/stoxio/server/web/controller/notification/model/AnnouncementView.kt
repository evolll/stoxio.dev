package com.lamprism.stoxio.server.web.controller.notification.model

import com.lamprism.stoxio.push.notification.Announcement
import com.lamprism.stoxio.push.notification.AnnouncementType
import com.lamprism.stoxio.push.notification.AnnouncementVisibility
import java.time.Instant

/**
 * Full web-layer projection of an announcement. Returned to admins managing announcements and as the
 * payload of each item in the user notification feed.
 *
 * @author RollW
 */
data class AnnouncementView(
    val id: String,
    val type: AnnouncementType,
    val title: String,
    val content: String,
    val visibility: AnnouncementVisibility,
    val publishedAt: Instant,
    val expiresAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(announcement: Announcement): AnnouncementView = AnnouncementView(
            id = announcement.resourceId,
            type = announcement.type,
            title = announcement.title,
            content = announcement.content,
            visibility = announcement.visibility,
            publishedAt = announcement.publishedAt,
            expiresAt = announcement.expiresAt,
            createdAt = announcement.createdAt,
            updatedAt = announcement.updatedAt,
        )
    }
}
