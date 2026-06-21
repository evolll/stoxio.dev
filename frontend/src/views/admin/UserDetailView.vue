<script setup lang="ts">
import {computed, onMounted, ref} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import {useI18n} from 'vue-i18n'
import {adminApi} from '@/lib/services'
import type {UserDetailVo} from '@/lib/types'
import {Badge} from '@/components/ui/badge'
import {Loader2} from 'lucide-vue-next'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()

const userId = computed(() => Number(route.params.userId))
const detail = ref<UserDetailVo | null>(null)
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    detail.value = await adminApi.userDetail(userId.value)
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('admin.loadFailed')
  } finally {
    loading.value = false
  }
}

function statusText(status: string): string {
  return t(`admin.userStatus.${status}`)
}

function statusVariant(status: string): 'default' | 'secondary' | 'destructive' | 'outline' {
  switch (status) {
    case 'ACTIVE':
      return 'secondary'
    case 'LOCKED':
      return 'outline'
    default:
      return 'destructive'
  }
}

interface RelatedEntry {
  key: string
  count: number
}

const entries = computed<RelatedEntry[]>(() => {
  const u = detail.value
  if (!u) {
    return []
  }
  return [
    { key: 'conversations', count: u.counts.conversations },
    { key: 'messages', count: u.counts.messages },
    { key: 'holdings', count: u.counts.holdings },
    { key: 'transactions', count: u.counts.transactions },
    { key: 'watchlist', count: u.counts.watchlist },
    { key: 'memory', count: u.counts.memory },
    { key: 'invitationUsages', count: u.counts.invitationUsages },
  ]
})

function navigateTo(key: string) {
  // Keys that don't follow the admin-user-{key} pattern
  const customRoutes: Record<string, { name: string; query?: Record<string, string> }> = {
    conversations: { name: 'admin-conversations', query: { userId: String(userId.value) } },
    messages: { name: 'admin-conversations', query: { userId: String(userId.value) } },
    invitationUsages: { name: 'admin-invitation-codes', query: { userId: String(userId.value) } },
  }
  const target = customRoutes[key]
  if (target) {
    router.push({ name: target.name, query: target.query })
  } else {
    router.push({ name: `admin-user-${key}`, params: { userId: userId.value } })
  }
}

function formatTokens(n: number): string {
  if (n >= 1_000_000) {
    return `${(n / 1_000_000).toFixed(1)}M`
  }
  if (n >= 1_000) {
    return `${(n / 1_000).toFixed(1)}K`
  }
  return String(n)
}

onMounted(load)
</script>

<template>
  <div>
    <p v-if="error" class="mb-4 text-destructive">{{ error }}</p>

    <div v-if="loading" class="flex items-center justify-center py-16">
      <Loader2 class="size-5 animate-spin text-muted-foreground" />
    </div>

    <template v-if="detail">
      <!-- User profile header -->
      <section class="rounded-lg border border-border/30 p-5">
        <div class="flex items-start gap-4">
          <div class="flex size-10 shrink-0 items-center justify-center rounded-full bg-muted text-lg font-semibold text-muted-foreground">
            {{ detail.user.username.charAt(0).toUpperCase() }}
          </div>
          <div class="min-w-0 flex-1">
            <div class="flex items-center gap-2">
              <span class="text-lg font-semibold">{{ detail.user.username }}</span>
              <Badge variant="outline" class="text-xs">{{ detail.user.role }}</Badge>
              <Badge :variant="statusVariant(detail.user.status)" class="text-xs">
                {{ statusText(detail.user.status) }}
              </Badge>
            </div>
            <p class="mt-1 text-sm text-muted-foreground">{{ detail.user.email || '—' }}</p>
            <p class="text-xs text-muted-foreground/70">
              {{ t('admin.userDetail.registeredAt') }}: {{ new Date(detail.user.createdAt).toLocaleString() }}
            </p>
          </div>
        </div>

        <!-- Token usage -->
        <div class="mt-4 grid grid-cols-4 gap-3 rounded-md border border-border/40 p-3">
          <div>
            <p class="text-[10px] uppercase tracking-wide text-muted-foreground">{{ t('admin.userDetail.inputTokens') }}</p>
            <p class="text-base font-semibold tabular-nums">{{ formatTokens(detail.tokenUsage.inputTokens) }}</p>
          </div>
          <div>
            <p class="text-[10px] uppercase tracking-wide text-muted-foreground">{{ t('admin.userDetail.outputTokens') }}</p>
            <p class="text-base font-semibold tabular-nums">{{ formatTokens(detail.tokenUsage.outputTokens) }}</p>
          </div>
          <div>
            <p class="text-[10px] uppercase tracking-wide text-muted-foreground">{{ t('admin.userDetail.totalTokens') }}</p>
            <p class="text-base font-semibold tabular-nums">{{ formatTokens(detail.tokenUsage.totalTokens) }}</p>
          </div>
          <div>
            <p class="text-[10px] uppercase tracking-wide text-muted-foreground">{{ t('admin.userDetail.measuredTurns') }}</p>
            <p class="text-base font-semibold tabular-nums">{{ detail.tokenUsage.measuredTurns }}</p>
          </div>
        </div>
      </section>

      <!-- Related data entries -->
      <section class="mt-4 space-y-1">
        <p class="text-xs font-medium uppercase tracking-wide text-muted-foreground">
          {{ t('admin.userDetail.relatedData') }}
        </p>
        <button
          v-for="entry in entries"
          :key="entry.key"
          type="button"
          class="row-hover flex w-full items-center justify-between rounded-lg px-4 py-2.5 text-left transition-colors hover:bg-accent/50"
          @click="navigateTo(entry.key)"
        >
          <span class="text-sm font-medium">{{ t(`admin.userDetail.entry.${entry.key}`) }}</span>
          <span class="text-sm tabular-nums text-muted-foreground">{{ entry.count }}</span>
        </button>
      </section>
    </template>
  </div>
</template>
