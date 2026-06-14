<script setup lang="ts">
// Admin overview: aggregate count cards from GET /admin/overview.
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { Users, Wallet, MessageSquare, LineChart, Newspaper, Loader2 } from 'lucide-vue-next'
import { adminApi } from '@/lib/services'
import type { OverviewVo } from '@/lib/types'

const { t } = useI18n()

const overview = ref<OverviewVo | null>(null)
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    overview.value = await adminApi.overview()
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

const statItems = [
  { key: 'userCount', labelKey: 'admin.counts.users', icon: Users },
  { key: 'holdingCount', labelKey: 'admin.counts.holdings', icon: Wallet },
  { key: 'conversationCount', labelKey: 'admin.counts.conversations', icon: MessageSquare },
  { key: 'quoteCount', labelKey: 'admin.counts.quotes', icon: LineChart },
  { key: 'newsCount', labelKey: 'admin.counts.news', icon: Newspaper },
] as const

onMounted(load)
</script>

<template>
  <div>
    <p v-if="error" class="mb-4 text-sm text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <div v-else class="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
      <div
        v-for="c in statItems"
        :key="c.key"
        class="flex items-center justify-between rounded-lg border border-border/60 px-4 py-4 transition-colors hover:border-border"
      >
        <div>
          <div class="text-sm text-muted-foreground">{{ t(c.labelKey) }}</div>
          <div class="mt-1 text-2xl font-semibold tabular-nums">
            {{ overview ? overview[c.key] : '--' }}
          </div>
        </div>
        <component :is="c.icon" class="size-7 text-muted-foreground" />
      </div>
    </div>
  </div>
</template>
