import { defineStore } from "pinia";
import { computed, ref } from "vue";
import { notificationApi } from "@/lib/services";
import type { AnnouncementVo, UserAnnouncementVo, UserNotificationVo } from "@/lib/types";

/**
 * A unified feed item. The bell merges two backend sources: broadcast announcements and per-user
 * notifications. Each keeps its own id space and read endpoint, so the source is tracked to route
 * read acknowledgements correctly.
 */
export interface FeedItem {
    source: "announcement" | "notification";
    id: string;
    type: string;
    title: string;
    content: string;
    link: string | null;
    read: boolean;
    createdAt: string;
}

export const useNotificationsStore = defineStore("notifications", () => {
    const banners = ref<AnnouncementVo[]>([]);
    const feed = ref<FeedItem[]>([]);
    const announcementUnread = ref(0);
    const notificationUnread = ref(0);
    const loading = ref(false);

    const dismissed = ref<Set<string>>(new Set());
    let unreadLoad: Promise<void> | null = null;

    const unreadCount = computed(() => announcementUnread.value + notificationUnread.value);

    const visibleBanners = computed(() =>
        banners.value.filter((b) => !dismissed.value.has(b.id) && b.visibility !== "NONE" && b.visibility !== "FEED"),
    );

    function dismissBanner(id: string) {
        dismissed.value.add(id);
    }

    /**
     * Loads the active banners and both feeds. Each call is independent: a source that errors (e.g.
     * the per-user notification endpoint not yet deployed) just contributes nothing.
     */
    async function refresh() {
        loading.value = true;
        try {
            await Promise.all([loadBanners(), loadFeed(), loadUnread()]);
        } finally {
            loading.value = false;
        }
    }

    async function loadBanners() {
        try {
            banners.value = (await notificationApi.activeAnnouncements()) ?? [];
        } catch {
            banners.value = [];
        }
    }

    async function loadFeed() {
        const [announcements, notifications] = await Promise.all([safeAnnouncementFeed(), safeNotificationFeed()]);
        const merged: FeedItem[] = [...announcements.map(fromAnnouncement), ...notifications.map(fromNotification)];
        merged.sort((a, b) => b.createdAt.localeCompare(a.createdAt));
        feed.value = merged;
    }

    async function loadUnread() {
        if (unreadLoad) {
            return unreadLoad;
        }
        unreadLoad = Promise.all([
            notificationApi
                .announcementUnreadCount()
                .then((r) => r?.count ?? 0)
                .catch(() => 0),
            notificationApi
                .notificationUnreadCount()
                .then((r) => r?.count ?? 0)
                .catch(() => 0),
        ])
            .then(([a, n]) => {
                announcementUnread.value = a;
                notificationUnread.value = n;
            })
            .finally(() => {
                unreadLoad = null;
            });
        return unreadLoad;
    }

    async function safeAnnouncementFeed(): Promise<UserAnnouncementVo[]> {
        try {
            return (await notificationApi.announcementFeed()) ?? [];
        } catch {
            return [];
        }
    }

    async function safeNotificationFeed(): Promise<UserNotificationVo[]> {
        try {
            return (await notificationApi.notificationFeed()) ?? [];
        } catch {
            return [];
        }
    }

    function fromAnnouncement(item: UserAnnouncementVo): FeedItem {
        return {
            source: "announcement",
            id: item.announcement.id,
            type: item.announcement.type,
            title: item.announcement.title,
            content: item.announcement.content,
            link: null,
            read: item.read,
            createdAt: item.announcement.publishedAt,
        };
    }

    function fromNotification(item: UserNotificationVo): FeedItem {
        return {
            source: "notification",
            id: item.id,
            type: item.type,
            title: item.title,
            content: item.content,
            link: item.link,
            read: item.readAt != null,
            createdAt: item.createdAt,
        };
    }

    async function markRead(item: FeedItem) {
        if (item.read) {
            return;
        }
        item.read = true;
        if (item.source === "announcement") {
            announcementUnread.value = Math.max(0, announcementUnread.value - 1);
            await notificationApi.readAnnouncement(item.id).catch(() => {});
        } else {
            notificationUnread.value = Math.max(0, notificationUnread.value - 1);
            await notificationApi.readNotification(item.id).catch(() => {});
        }
    }

    async function markAllRead() {
        feed.value.forEach((item) => {
            item.read = true;
        });
        announcementUnread.value = 0;
        notificationUnread.value = 0;
        await Promise.all([
            notificationApi.readAllAnnouncements().catch(() => {}),
            notificationApi.readAllNotifications().catch(() => {}),
        ]);
    }

    function reset() {
        banners.value = [];
        feed.value = [];
        announcementUnread.value = 0;
        notificationUnread.value = 0;
    }

    return {
        banners,
        feed,
        unreadCount,
        visibleBanners,
        loading,
        refresh,
        loadUnread,
        dismissBanner,
        markRead,
        markAllRead,
        reset,
    };
});
