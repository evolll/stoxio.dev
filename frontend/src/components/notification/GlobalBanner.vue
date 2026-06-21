<script setup lang="ts">
// Rotating global banner bar shown below the navbar. Auto-advances every 5 seconds
// when there are multiple banners; pauses on hover. Click opens a detail dialog
// with markdown-rendered content. Dismiss triggers a slide-up animation.
import {computed, onBeforeUnmount, onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {Info, TriangleAlert, Wrench, X} from 'lucide-vue-next'
import type {Component} from 'vue'
import {useNotificationsStore} from '@/stores/notifications'
import type {AnnouncementType, AnnouncementVo} from '@/lib/types'
import MarkdownText from '@/components/MarkdownText.vue'
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

const ROTATE_INTERVAL_MS = 5000
const PROGRESS_TICK_MS = 50

const notifications = useNotificationsStore()
const {t} = useI18n()

const banners = computed<AnnouncementVo[]>(() => notifications.visibleBanners)

const activeIndex = ref(0)
const progressPct = ref(0)
const hovered = ref(false)
const dismissing = ref(false)
const detailOpen = ref(false)
const selectedBanner = ref<AnnouncementVo | null>(null)

let rotateTimer: ReturnType<typeof setInterval> | null = null
let progressTimer: ReturnType<typeof setInterval> | null = null

const currentBanner = computed(() => {
  if (banners.value.length === 0) {
    return null
  }
  if (activeIndex.value >= banners.value.length) {
    activeIndex.value = 0
  }
  return banners.value[activeIndex.value]
})

function startRotation() {
  stopRotation()
  progressPct.value = 0
  const tick = PROGRESS_TICK_MS
  const totalTicks = ROTATE_INTERVAL_MS / tick
  let tickCount = 0
  progressTimer = setInterval(() => {
    if (hovered.value) {
      return
    }
    tickCount++
    progressPct.value = Math.min((tickCount / totalTicks) * 100, 100)
  }, tick)
  rotateTimer = setInterval(() => {
    if (hovered.value) {
      return
    }
    advance()
  }, ROTATE_INTERVAL_MS)
}

function stopRotation() {
  if (rotateTimer != null) {
    clearInterval(rotateTimer)
    rotateTimer = null
  }
  if (progressTimer != null) {
    clearInterval(progressTimer)
    progressTimer = null
  }
}

function advance() {
  if (banners.value.length <= 1) {
    return
  }
  activeIndex.value = (activeIndex.value + 1) % banners.value.length
  progressPct.value = 0
}

function dismiss() {
  dismissing.value = true
  setTimeout(() => {
    const banner = currentBanner.value
    if (banner) {
      notifications.dismissBanner(banner.id)
    }
    dismissing.value = false
    if (banners.value.length === 0) {
      activeIndex.value = 0
    } else if (activeIndex.value >= banners.value.length) {
      activeIndex.value = 0
    }
  }, 250)
}

function openDetail() {
  const banner = currentBanner.value
  if (!banner) {
    return
  }
  selectedBanner.value = banner
  detailOpen.value = true
}

function iconFor(type: AnnouncementType): Component {
  switch (type) {
    case 'WARNING':
      return TriangleAlert
    case 'MAINTENANCE':
      return Wrench
    default:
      return Info
  }
}

function bannerClass(type: AnnouncementType): string {
  switch (type) {
    case 'WARNING':
      return 'border-amber-500/40 bg-amber-500/10 text-amber-700 dark:text-amber-300'
    case 'MAINTENANCE':
      return 'border-purple-500/40 bg-purple-500/10 text-purple-700 dark:text-purple-300'
    default:
      return 'border-blue-500/40 bg-blue-500/10 text-blue-700 dark:text-blue-300'
  }
}

onMounted(() => {
  if (banners.value.length > 1) {
    startRotation()
  }
})

onBeforeUnmount(() => {
  stopRotation()
})
</script>

<template>
  <Transition name="banner-slide">
    <div
      v-if="currentBanner && !dismissing"
      class="relative overflow-hidden border-b border-l-2"
      :class="bannerClass(currentBanner.type)"
      @mouseenter="hovered = true"
      @mouseleave="hovered = false"
    >
      <div
        class="flex cursor-pointer items-center gap-2 px-4 py-1.5 pr-8"
        @click="openDetail"
      >
        <component :is="iconFor(currentBanner.type)" class="size-3.5 shrink-0" />
        <span class="truncate text-xs font-medium">{{ currentBanner.title }}</span>
        <span
          v-if="currentBanner.content"
          class="truncate text-xs opacity-70"
        >{{ currentBanner.content }}</span>
      </div>
      <button
        type="button"
        class="absolute right-1 top-1/2 -translate-y-1/2 flex size-6 shrink-0 items-center justify-center rounded-md opacity-60 transition-opacity hover:opacity-100"
        :aria-label="'Dismiss'"
        @click.stop="dismiss"
      >
        <X class="size-3.5" />
      </button>
      <!-- Progress bar for auto-rotation -->
      <div
        v-if="banners.length > 1"
        class="h-0.5 w-full bg-black/10 dark:bg-white/10"
      >
        <div
          class="h-full bg-current opacity-50 transition-all"
          :style="{ width: `${progressPct}%`, transitionDuration: `${PROGRESS_TICK_MS}ms` }"
        />
      </div>
    </div>
  </Transition>

  <!-- Detail dialog -->
  <Dialog v-model:open="detailOpen">
    <DialogContent>
      <DialogHeader>
        <DialogTitle>
          <component
            :is="iconFor(selectedBanner?.type ?? 'INFO')"
            class="mr-2 inline size-4"
          />
          {{ selectedBanner?.title }}
        </DialogTitle>
      </DialogHeader>
      <MarkdownText
        v-if="selectedBanner?.content"
        :source="selectedBanner.content"
      />
      <p v-else class="text-sm text-muted-foreground">
        {{ t('notification.banner.noContent') }}
      </p>
    </DialogContent>
  </Dialog>
</template>

<style scoped>
.banner-slide-enter-active {
  transition: transform 0.25s cubic-bezier(0.4, 0, 0.2, 1),
              opacity 0.18s cubic-bezier(0.4, 0, 0.2, 1);
}
.banner-slide-leave-active {
  transition: transform 0.2s cubic-bezier(0.4, 0, 1, 1),
              opacity 0.15s cubic-bezier(0.4, 0, 1, 1);
}
.banner-slide-enter-from,
.banner-slide-leave-to {
  transform: translateY(-100%);
  opacity: 0;
}
</style>
