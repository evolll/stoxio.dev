<script setup lang="ts">
import {computed, onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {MessageSquare, MessageSquarePlus, PanelLeftClose, PanelLeftOpen} from 'lucide-vue-next'
import {advisorApi} from '@/lib/services'
import type {ConversationView} from '@/lib/types'

const props = defineProps<{
  activeId?: string
  collapsed?: boolean
}>()

const emit = defineEmits<{
  select: [id: string]
  newChat: []
  toggle: []
}>()

const { t } = useI18n()

const loading = ref(true)
const conversations = ref<ConversationView[]>([])

const lastConversation = computed(() => conversations.value[0] ?? null)

async function load() {
  loading.value = true
  try {
    const page = await advisorApi.conversations(0, 50)
    conversations.value = page.content
  } catch {
    // silently ignore — sidebar is non-critical
  } finally {
    loading.value = false
  }
}

function formatTime(dateStr: string): string {
  const d = new Date(dateStr)
  const now = new Date()
  const diffMs = now.getTime() - d.getTime()
  const diffMin = Math.floor(diffMs / 60_000)
  if (diffMin < 1) {
      return t('chat.time.justNow')
  }
  if (diffMin < 60) {
      return t('chat.time.minutesAgo', { n: diffMin })
  }
  const diffHr = Math.floor(diffMin / 60)
  if (diffHr < 24) {
      return t('chat.time.hoursAgo', { n: diffHr })
  }
  const diffDay = Math.floor(diffHr / 24)
  if (diffDay < 7) {
      return t('chat.time.daysAgo', { n: diffDay })
  }
  return d.toLocaleDateString()
}

onMounted(load)

defineExpose({ load, lastConversation })
</script>

<template>
  <div
    class="flex h-full shrink-0 flex-col overflow-hidden border-r border-border bg-card transition-[width] duration-300 ease-in-out"
    :style="{ width: collapsed ? '2.5rem' : '16rem' }"
  >
    <!-- Collapsed: icon buttons -->
    <div
      v-show="collapsed"
      class="flex w-10 shrink-0 flex-col items-center gap-1 pt-3"
    >
      <button
        class="flex size-7 items-center justify-center rounded-md text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
        :title="t('chat.showHistory')"
        @click="emit('toggle')"
      >
        <PanelLeftOpen class="size-4" />
      </button>
      <button
        class="flex size-7 items-center justify-center rounded-md text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
        :title="t('chat.newChat')"
        @click="emit('newChat')"
      >
        <MessageSquarePlus class="size-4" />
      </button>
    </div>

    <!-- Expanded: full sidebar content -->
    <div v-show="!collapsed" class="flex w-64 flex-1 flex-col">
      <!-- Header -->
      <div class="flex items-center justify-between border-b border-border px-3 py-3">
        <div class="flex items-center gap-1.5">
          <button
            class="flex size-7 items-center justify-center rounded-md text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
            :title="t('chat.hideHistory')"
            @click="emit('toggle')"
          >
            <PanelLeftClose class="size-4" />
          </button>
          <h3 class="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
            {{ t('chat.history') }}
          </h3>
        </div>
        <button
          class="flex size-7 items-center justify-center rounded-md text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
          :title="t('chat.newChat')"
          @click="emit('newChat')"
        >
          <MessageSquarePlus class="size-4" />
        </button>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="flex flex-col gap-2 p-3">
        <div v-for="i in 5" :key="i" class="skeleton h-12 w-full rounded-lg" />
      </div>

      <!-- Empty -->
      <div v-else-if="conversations.length === 0" class="flex flex-1 items-center justify-center p-4">
        <p class="text-center text-xs text-muted-foreground">{{ t('chat.noHistory') }}</p>
      </div>

      <!-- List -->
      <div v-else class="flex-1 overflow-y-auto">
        <button
          v-for="c in conversations"
          :key="c.id"
          class="flex w-full flex-col gap-0.5 px-3 py-2.5 text-left transition-colors hover:bg-muted"
          :class="activeId === c.id ? 'bg-muted' : ''"
          @click="emit('select', c.id)"
        >
          <div class="flex items-center gap-2">
            <MessageSquare class="size-3.5 shrink-0 text-muted-foreground" />
            <span class="truncate text-sm text-foreground">{{ c.title || t('chat.untitled') }}</span>
          </div>
          <span class="pl-5.5 text-xs text-muted-foreground">{{ formatTime(c.createdAt) }}</span>
        </button>
      </div>
    </div>
  </div>
</template>
