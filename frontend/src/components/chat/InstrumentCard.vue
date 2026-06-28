<script setup lang="ts">
import {computed, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {RouterLink} from 'vue-router'
import {marketApi, newsApi} from '@/lib/services'
import type {Candle, DirectiveSnapshot, Instrument, NewsItem, Quote} from '@/lib/types'
import {formatMoney, formatPercent, trendClass} from '@/lib/format'
import {splitInstrumentId} from '@/lib/instrument'
import {usePrefsStore} from '@/stores/prefs'
import PriceChart from '@/components/PriceChart.vue'
import {Card, CardContent} from '@/components/ui/card'
import {Badge} from '@/components/ui/badge'

const props = defineProps<{
  instrumentId: string
  snapshot?: DirectiveSnapshot
}>()

const { t } = useI18n()
const prefs = usePrefsStore()
const split = computed(() => splitInstrumentId(props.instrumentId))
const quote = ref<Quote | null>(null)
const instrumentName = ref<string | null>(null)
const candles = ref<Candle[]>([])
const news = ref<NewsItem[]>([])
const loading = ref(true)

async function load() {
  loading.value = true
  const snap = snapshotRecord(props.snapshot)
  if (snap) {
    quote.value = objectOf<Quote>(snap.quote)
    instrumentName.value = objectOf<Instrument>(snap.instrument)?.name ?? null
    candles.value = arrayOf<Candle>(snap.candles)
    news.value = []
    loading.value = false
    return
  }
  try {
    const [q, c, n, inst] = await Promise.all([
      marketApi.quote(props.instrumentId, prefs.displayCurrency).catch(() => null),
      marketApi.candles(props.instrumentId, 30).catch(() => []),
      newsApi.bySymbol(props.instrumentId, 4).catch(() => []),
      marketApi.instrument(props.instrumentId).catch(() => null),
    ])
    quote.value = q
    instrumentName.value = inst?.name ?? null
    candles.value = c ?? []
    news.value = n ?? []
  } catch {
    // Non-fatal
  } finally {
    loading.value = false
  }
}

function snapshotRecord(snapshot: DirectiveSnapshot | undefined): Record<string, unknown> | null {
  return isRecord(snapshot?.data) ? snapshot.data : null
}

function objectOf<T>(value: unknown): T | null {
  return isRecord(value) ? value as T : null
}

function arrayOf<T>(value: unknown): T[] {
  return Array.isArray(value) ? value.filter(isRecord) as T[] : []
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

watch(() => [props.instrumentId, props.snapshot], load, { immediate: true })
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="p-4">
      <div v-if="loading" class="space-y-3">
        <div class="skeleton h-6 w-24 rounded" />
        <div class="skeleton h-4 w-32 rounded" />
        <div class="skeleton h-[200px] rounded-xl" />
      </div>
      <template v-else>
        <!-- Symbol + Price -->
        <div class="mb-3 flex items-start justify-between">
          <div>
            <RouterLink
              :to="{ name: 'instrument', params: { instrumentId } }"
              class="flex items-center gap-1.5 text-lg font-bold hover:underline"
            >
              {{ split.code }}
              <Badge v-if="split.type" variant="secondary" class="text-[10px]">{{ split.type }}</Badge>
            </RouterLink>
            <div class="text-sm text-muted-foreground">{{ instrumentName ?? '—' }}</div>
          </div>
          <div class="text-right">
            <div class="text-hero text-xl text-foreground">{{ formatMoney(quote?.last) }}</div>
            <div class="text-sm font-semibold tabular-nums" :class="trendClass(quote?.changePercent)">
              {{ formatPercent(quote?.changePercent) }}
            </div>
          </div>
        </div>
        <!-- Chart -->
        <PriceChart bare :candles="candles" :height="200" />
        <!-- News (compact) -->
        <div v-if="news.length" class="mt-3 space-y-1">
          <div
            v-for="(n, ni) in news.slice(0, 2)"
            :key="ni"
            class="rounded-md p-1.5 text-sm"
          >
            <div class="line-clamp-1 font-medium">{{ n.title }}</div>
            <div class="text-muted-foreground">{{ n.source }}</div>
          </div>
        </div>
        <!-- View full details -->
        <div class="mt-2 text-right">
          <RouterLink
            :to="{ name: 'instrument', params: { instrumentId } }"
            class="text-xs text-muted-foreground hover:text-primary transition-colors"
          >
            {{ t('chat.viewFullDetails') }} →
          </RouterLink>
        </div>
      </template>
    </CardContent>
  </Card>
</template>
