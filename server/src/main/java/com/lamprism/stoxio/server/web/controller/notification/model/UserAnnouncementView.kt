package com.lamprism.stoxio.server.web.controller.notification.model

import com.lamprism.stoxio.push.notification.UserAnnouncement

/**
 * An announcement paired with the caller's read flag. The unit of the user notification feed.
 *
 * @author RollW
 */
data class UserAnnouncementView(
    val announcement: AnnouncementView,
    val read: Boolean,
) {
    companion object {
        @JvmStatic
        fun from(userAnnouncement: UserAnnouncement): UserAnnouncementView = UserAnnouncementView(
            announcement = AnnouncementView.from(userAnnouncement.announcement),
            read = userAnnouncement.read,
        )
    }
}
