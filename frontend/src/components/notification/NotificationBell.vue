<script setup lang="ts">
// Navbar bell: unread badge + dropdown notification center. Aggregates broadcast announcements and
// per-user notifications into one feed; opening the center loads it, and items mark read on click.
import { onMounted, onUnmounted, ref } from "vue";
import { useRouter } from "vue-router";
import { useI18n } from "vue-i18n";
import { Bell, Check, Info, TriangleAlert, Wrench } from "lucide-vue-next";
import { useNotificationsStore, type FeedItem } from "@/stores/notifications";
import { Button } from "@/components/ui/button";
import { DropdownMenu, DropdownMenuContent, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import AnnouncementDetailDialog from "@/components/notification/AnnouncementDetailDialog.vue";

const { t } = useI18n();
const router = useRouter();
const notifications = useNotificationsStore();

const open = ref(false);
const detailItem = ref<FeedItem | null>(null);
const detailOpen = ref(false);
// Poll the unread count so the badge stays current without a full feed reload.
const POLL_MS = 60_000;
let pollTimer: ReturnType<typeof setInterval> | undefined;

function iconFor(type: string) {
    switch (type) {
        case "WARNING":
            return TriangleAlert;
        case "MAINTENANCE":
            return Wrench;
        case "ALERT":
            return TriangleAlert;
        default:
            return Info;
    }
}

async function onOpenChange(value: boolean) {
    open.value = value;
    if (value) {
        await notifications.refresh();
    }
}

function onItemClick(item: FeedItem) {
    notifications.markRead(item);
    if (item.content) {
        detailItem.value = item;
        detailOpen.value = true;
        return;
    }
    if (item.link) {
        open.value = false;
        router.push(item.link);
    }
}

function relativeTime(iso: string): string {
    return new Date(iso).toLocaleString();
}

onMounted(() => {
    notifications.loadUnread();
    pollTimer = setInterval(() => notifications.loadUnread(), POLL_MS);
});

onUnmounted(() => {
    if (pollTimer) {
        clearInterval(pollTimer);
    }
});
</script>

<template>
  <DropdownMenu :open="open" @update:open="onOpenChange">
    <DropdownMenuTrigger as-child>
      <Button variant="ghost" size="icon-sm" class="relative size-10 sm:size-8" :aria-label="t('notification.title')">
        <Bell class="size-4" />
        <span
          v-if="notifications.unreadCount > 0"
          class="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-destructive px-1 text-[10px] font-medium text-destructive-foreground"
        >
          {{ notifications.unreadCount > 99 ? "99+" : notifications.unreadCount }}
        </span>
      </Button>
    </DropdownMenuTrigger>
    <DropdownMenuContent align="end" class="w-[min(20rem,calc(100vw-2rem))] p-0">
      <!-- Header: title + mark-all-read -->
      <div class="flex items-center justify-between border-b border-border/60 px-3 py-2">
        <span class="text-sm font-semibold">{{ t("notification.title") }}</span>
        <button
          v-if="notifications.unreadCount > 0"
          type="button"
          class="hover-surface flex items-center gap-1 rounded-md px-1.5 py-1 text-xs text-muted-foreground"
          @click="notifications.markAllRead()"
        >
          <Check class="size-3" />
          {{ t("notification.markAllRead") }}
        </button>
      </div>

      <div class="max-h-96 overflow-y-auto">
        <button
          v-for="item in notifications.feed"
          :key="`${item.source}-${item.id}`"
          type="button"
          class="row-hover flex w-full items-start gap-2.5 border-b border-border/40 px-3 py-2.5 text-left last:border-0"
          @click="onItemClick(item)"
        >
          <component :is="iconFor(item.type)" class="mt-0.5 size-4 shrink-0 text-muted-foreground" />
          <div class="min-w-0 flex-1">
            <div class="flex items-center gap-2">
              <span class="truncate text-sm font-medium" :class="item.read ? 'text-muted-foreground' : ''">
                {{ item.title }}
              </span>
              <span v-if="!item.read" class="size-1.5 shrink-0 rounded-full bg-destructive" />
            </div>
            <p v-if="item.content" class="mt-0.5 line-clamp-2 text-xs text-muted-foreground">{{ item.content }}</p>
            <p class="mt-1 text-[10px] text-muted-foreground/70">{{ relativeTime(item.createdAt) }}</p>
          </div>
        </button>

        <p v-if="!notifications.feed.length" class="px-3 py-8 text-center text-sm text-muted-foreground">
          {{ t("notification.empty") }}
        </p>
      </div>
    </DropdownMenuContent>
  </DropdownMenu>

  <AnnouncementDetailDialog
    v-model:open="detailOpen"
    :type="detailItem?.type ?? 'INFO'"
    :title="detailItem?.title ?? ''"
    :content="detailItem?.content ?? ''"
  />
</template>
