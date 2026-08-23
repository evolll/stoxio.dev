<script setup lang="ts">
// Rotating global banner bar shown below the navbar. Auto-advances every 5 seconds
// when there are multiple banners; pauses on hover. Click opens a detail dialog
// with markdown-rendered content. Dismiss triggers a slide-up animation.
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { ChevronDown, ChevronUp, Info, TriangleAlert, Wrench, X } from "lucide-vue-next";
import type { Component } from "vue";
import { useNotificationsStore } from "@/stores/notifications";
import type { AnnouncementType, AnnouncementVo } from "@/lib/types";
import AnnouncementDetailDialog from "@/components/notification/AnnouncementDetailDialog.vue";

const ROTATE_INTERVAL_MS = 5000;
const PROGRESS_TICK_MS = 50;

const notifications = useNotificationsStore();

const banners = computed<AnnouncementVo[]>(() => notifications.visibleBanners);

const activeIndex = ref(0);
const progressPct = ref(0);
const hovered = ref(false);
const dismissing = ref(false);
const detailOpen = ref(false);
const selectedBanner = ref<AnnouncementVo | null>(null);
const transitionDirection = ref<"up" | "down">("up");

let rotateTimer: ReturnType<typeof setInterval> | null = null;
let progressTimer: ReturnType<typeof setInterval> | null = null;

const currentBanner = computed(() => {
    if (banners.value.length === 0) {
        return null;
    }
    if (activeIndex.value >= banners.value.length) {
        activeIndex.value = 0;
    }
    return banners.value[activeIndex.value];
});

function startRotation() {
    stopRotation();
    progressPct.value = 0;
    const tick = PROGRESS_TICK_MS;
    const totalTicks = ROTATE_INTERVAL_MS / tick;
    let tickCount = 0;
    progressTimer = setInterval(() => {
        if (hovered.value) {
            return;
        }
        tickCount++;
        progressPct.value = Math.min((tickCount / totalTicks) * 100, 100);
    }, tick);
    rotateTimer = setInterval(() => {
        if (hovered.value) {
            return;
        }
        advance();
    }, ROTATE_INTERVAL_MS);
}

function stopRotation() {
    if (rotateTimer != null) {
        clearInterval(rotateTimer);
        rotateTimer = null;
    }
    if (progressTimer != null) {
        clearInterval(progressTimer);
        progressTimer = null;
    }
}

function retreat() {
    if (banners.value.length <= 1) {
        return;
    }
    transitionDirection.value = "down";
    activeIndex.value = (activeIndex.value - 1 + banners.value.length) % banners.value.length;
    progressPct.value = 0;
    restartRotation();
}

function advance() {
    if (banners.value.length <= 1) {
        return;
    }
    transitionDirection.value = "up";
    activeIndex.value = (activeIndex.value + 1) % banners.value.length;
    progressPct.value = 0;
    restartRotation();
}

function restartRotation() {
    if (banners.value.length > 1) {
        startRotation();
    }
}

function dismiss() {
    dismissing.value = true;
    setTimeout(() => {
        const banner = currentBanner.value;
        if (banner) {
            notifications.dismissBanner(banner.id);
        }
        dismissing.value = false;
        if (banners.value.length === 0) {
            activeIndex.value = 0;
        } else if (activeIndex.value >= banners.value.length) {
            activeIndex.value = 0;
        }
    }, 250);
}

function openDetail() {
    const banner = currentBanner.value;
    if (!banner) {
        return;
    }
    selectedBanner.value = banner;
    detailOpen.value = true;
}

function iconFor(type: AnnouncementType): Component {
    switch (type) {
        case "WARNING":
            return TriangleAlert;
        case "MAINTENANCE":
            return Wrench;
        default:
            return Info;
    }
}

function bannerClass(type: AnnouncementType): string {
    switch (type) {
        case "WARNING":
            return "banner-warning";
        case "MAINTENANCE":
            return "banner-maintenance";
        default:
            return "banner-info";
    }
}

onMounted(() => {
    if (banners.value.length > 1) {
        startRotation();
    }
});

onBeforeUnmount(() => {
    stopRotation();
});
</script>

<template>
  <Transition name="banner-slide">
    <div
      v-if="currentBanner && !dismissing"
      class="relative overflow-hidden"
      :class="bannerClass(currentBanner.type)"
      @mouseenter="hovered = true"
      @mouseleave="hovered = false"
    >
      <Transition :name="'banner-switch-' + transitionDirection" mode="out-in">
        <div :key="activeIndex" class="flex cursor-pointer items-center gap-2 px-6 py-2.5 pr-20" @click="openDetail">
          <component :is="iconFor(currentBanner.type)" class="size-3.5 shrink-0" />
          <span class="truncate text-xs font-medium">{{ currentBanner.title }}</span>
          <span v-if="currentBanner.content" class="truncate text-xs opacity-70">{{ currentBanner.content }}</span>
        </div>
      </Transition>
      <div class="absolute right-1 top-1/2 -translate-y-1/2 flex items-center gap-0.5">
        <button
          v-if="banners.length > 1"
          type="button"
          class="flex size-5 shrink-0 items-center justify-center rounded opacity-60 transition-opacity hover:opacity-100"
          :aria-label="'Previous banner'"
          @click.stop="retreat"
        >
          <ChevronUp class="size-3.5" />
        </button>
        <button
          v-if="banners.length > 1"
          type="button"
          class="flex size-5 shrink-0 items-center justify-center rounded opacity-60 transition-opacity hover:opacity-100"
          :aria-label="'Next banner'"
          @click.stop="advance"
        >
          <ChevronDown class="size-3.5" />
        </button>
        <button
          type="button"
          class="flex size-6 shrink-0 items-center justify-center rounded-md opacity-60 transition-opacity hover:opacity-100"
          :aria-label="'Dismiss'"
          @click.stop="dismiss"
        >
          <X class="size-3.5" />
        </button>
      </div>
      <!-- Progress bar for auto-rotation -->
      <div v-if="banners.length > 1" class="h-0.5 w-full bg-[color-mix(in_oklch,var(--foreground),8%,transparent)]">
        <div
          class="h-full bg-current opacity-50 transition-all"
          :style="{ width: `${progressPct}%`, transitionDuration: `${PROGRESS_TICK_MS}ms` }"
        />
      </div>
    </div>
  </Transition>

  <AnnouncementDetailDialog
    v-model:open="detailOpen"
    :type="selectedBanner?.type ?? 'INFO'"
    :title="selectedBanner?.title ?? ''"
    :content="selectedBanner?.content ?? ''"
  />
</template>

<style scoped>
.banner-slide-enter-active {
  transition:
    transform 0.25s cubic-bezier(0.4, 0, 0.2, 1),
    opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}
.banner-slide-leave-active {
  transition:
    transform 0.2s cubic-bezier(0.4, 0, 1, 1),
    opacity 0.15s cubic-bezier(0.4, 0, 1, 1);
}
.banner-slide-enter-from,
.banner-slide-leave-to {
  transform: translateY(-100%);
  opacity: 0;
}

.banner-switch-up-enter-active,
.banner-switch-up-leave-active,
.banner-switch-down-enter-active,
.banner-switch-down-leave-active {
  transition:
    transform 0.2s cubic-bezier(0.4, 0, 0.2, 1),
    opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}

.banner-switch-up-enter-from {
  transform: translateY(8px);
  opacity: 0;
}
.banner-switch-up-leave-to {
  transform: translateY(-8px);
  opacity: 0;
}

.banner-switch-down-enter-from {
  transform: translateY(-8px);
  opacity: 0;
}
.banner-switch-down-leave-to {
  transform: translateY(8px);
  opacity: 0;
}

.banner-info {
  background: color-mix(in oklch, var(--chart-2) 10%, var(--background));
  color: var(--chart-2);
}
.banner-warning {
  background: color-mix(in oklch, var(--chart-4) 10%, var(--background));
  color: var(--chart-4);
}
.banner-maintenance {
  background: color-mix(in oklch, var(--chart-5) 10%, var(--background));
  color: var(--chart-5);
}
</style>
