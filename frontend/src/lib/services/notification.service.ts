import { apiDelete, apiGet, apiPost, apiPut } from "../api";
import type {
    AnnouncementRequest,
    AnnouncementVo,
    UnreadCountVo,
    UserAnnouncementVo,
    UserNotificationVo,
} from "../types";

/**
 * Admin announcement management (broadcast notices). Mirrors the @AdminApi REST resource under
 * /admin/announcements.
 */
export const adminAnnouncementApi = {
    list: () => apiGet<AnnouncementVo[]>("/admin/announcements"),
    get: (announcementId: string) => apiGet<AnnouncementVo>(`/admin/announcements/${announcementId}`),
    create: (body: AnnouncementRequest) => apiPost<AnnouncementVo>("/admin/announcements", body),
    update: (announcementId: string, body: AnnouncementRequest) =>
        apiPut<AnnouncementVo>(`/admin/announcements/${announcementId}`, body),
    setVisibility: (announcementId: string, visibility: string) =>
        apiPut<AnnouncementVo>(`/admin/announcements/${announcementId}/visibility`, { visibility }),
    remove: (announcementId: string) => apiDelete<void>(`/admin/announcements/${announcementId}`),
};

/**
 * User-facing notification feed. The bell aggregates two sources: broadcast announcements and
 * per-user notifications (scheduled tasks, price alerts). Each source has its own read state, so the
 * bell badge sums both unread counts.
 */
export const notificationApi = {
    // Broadcast announcements: active banners + personal read state.
    activeAnnouncements: () => apiGet<AnnouncementVo[]>("/announcements/active"),
    announcementFeed: () => apiGet<UserAnnouncementVo[]>("/announcements"),
    announcementUnreadCount: () => apiGet<UnreadCountVo>("/announcements/unread-count"),
    readAnnouncement: (announcementId: string) => apiPut<void>(`/announcements/${announcementId}/read`, {}),
    readAllAnnouncements: () => apiPut<void>("/announcements/read", {}),

    // Per-user notifications (provided by the scheduling backend).
    notificationFeed: () => apiGet<UserNotificationVo[]>("/notifications"),
    notificationUnreadCount: () => apiGet<UnreadCountVo>("/notifications/unread-count"),
    readNotification: (notificationId: string) => apiPut<void>(`/notifications/${notificationId}/read`, {}),
    readAllNotifications: () => apiPut<void>("/notifications/read", {}),
};
