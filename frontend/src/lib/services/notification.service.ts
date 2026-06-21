import {apiDelete, apiGet, apiPost, apiPut} from '../api'
import type {
  AnnouncementRequest,
  AnnouncementVo,
  UnreadCountVo,
  UserAnnouncementVo,
  UserNotificationVo,
} from '../types'

/**
 * Admin announcement management (broadcast notices). Mirrors the @AdminApi REST resource under
 * /admin/announcements.
 */
export const adminAnnouncementApi = {
  list: () => apiGet<AnnouncementVo[]>('/admin/announcements'),
  get: (id: string) => apiGet<AnnouncementVo>(`/admin/announcements/${id}`),
  create: (body: AnnouncementRequest) => apiPost<AnnouncementVo>('/admin/announcements', body),
  update: (id: string, body: AnnouncementRequest) =>
    apiPut<AnnouncementVo>(`/admin/announcements/${id}`, body),
  setVisibility: (id: string, visibility: string) =>
    apiPut<AnnouncementVo>(`/admin/announcements/${id}/visibility`, { visibility }),
  remove: (id: string) => apiDelete<void>(`/admin/announcements/${id}`),
}

/**
 * User-facing notification feed. The bell aggregates two sources: broadcast announcements and
 * per-user notifications (scheduled tasks, price alerts). Each source has its own read state, so the
 * bell badge sums both unread counts.
 */
export const notificationApi = {
  // Broadcast announcements: active banners + personal read state.
  activeAnnouncements: () => apiGet<AnnouncementVo[]>('/announcements/active'),
  announcementFeed: () => apiGet<UserAnnouncementVo[]>('/announcements'),
  announcementUnreadCount: () => apiGet<UnreadCountVo>('/announcements/unread-count'),
  readAnnouncement: (id: string) => apiPost<void>(`/announcements/${id}/read`),
  readAllAnnouncements: () => apiPost<void>('/announcements/read-all'),

  // Per-user notifications (provided by the scheduling backend).
  notificationFeed: () => apiGet<UserNotificationVo[]>('/notifications'),
  notificationUnreadCount: () => apiGet<UnreadCountVo>('/notifications/unread-count'),
  readNotification: (id: string) => apiPost<void>(`/notifications/${id}/read`),
  readAllNotifications: () => apiPost<void>('/notifications/read-all'),
}
