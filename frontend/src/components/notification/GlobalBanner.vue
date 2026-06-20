<script setup lang="ts">
// Global announcement banners shown at the top of the app shell. Stacks every active banner the
// user has not dismissed; color and icon follow the announcement type.
import {computed} from 'vue'
import {Info, TriangleAlert, Wrench, X} from 'lucide-vue-next'
import {useNotificationsStore} from '@/stores/notifications'
import type {AnnouncementType} from '@/lib/types'

const notifications = useNotificationsStore()

const banners = computed(() => notifications.visibleBanners)

// Tailwind classes per type. Depth comes from a left accent border + tinted background, matching the
// Robinhood-style no-shadow convention.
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

function iconFor(type: AnnouncementType) {
  switch (type) {
    case 'WARNING':
      return TriangleAlert
    case 'MAINTENANCE':
      return Wrench
    default:
      return Info
  }
}
</script>

<template>
  <div v-if="banners.length" class="space-y-px">
    <div
      v-for="banner in banners"
      :key="banner.id"
      class="flex items-start gap-3 border-b border-l-2 px-4 py-2.5"
      :class="bannerClass(banner.type)"
    >
      <component :is="iconFor(banner.type)" class="mt-0.5 size-4 shrink-0" />
      <div class="min-w-0 flex-1">
        <p class="text-sm font-medium">{{ banner.title }}</p>
        <p v-if="banner.content" class="mt-0.5 text-sm opacity-90">{{ banner.content }}</p>
      </div>
      <button
        type="button"
        class="hover-surface -mr-1 flex size-6 shrink-0 items-center justify-center rounded-md opacity-70 transition-opacity hover:opacity-100"
        :aria-label="'dismiss'"
        @click="notifications.dismissBanner(banner.id)"
      >
        <X class="size-3.5" />
      </button>
    </div>
  </div>
</template>
