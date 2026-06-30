<script setup lang="ts">
// Compact index board showing major A-share, US, and HK indices.
// Fetches quotes in parallel and renders a grid of clickable items.
// When `quotes` prop is provided, uses it instead of self-fetching.
import {onMounted, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {RouterLink} from 'vue-router'
import {TrendingDown, TrendingUp} from 'lucide-vue-next'
import {marketApi} from '@/lib/services'
import type {Quote} from '@/lib/types'
import {formatMoney, formatPercent, trendClass} from '@/lib/format'
import {usePrefsStore} from '@/stores/prefs'

export interface IndexQuote {
  id: string
  label: string
  quote: Quote | null
}

const { t } = useI18n()
const prefs = usePrefsStore()

const props = withDefaults(
  defineProps<{
    quotes?: IndexQuote[]
  }>(),
  { quotes: undefined },
)

const INDICES = [
  { id: 'INDEX.CN.000001', label: '上证' },
  { id: 'INDEX.CN.399001', label: '深证' },
  { id: 'INDEX.CN.399006', label: '创业板' },
  { id: 'INDEX.US.DJIA', label: '道琼斯' },
  { id: 'INDEX.US.NDX', label: '纳斯达克' },
  { id: 'INDEX.US.SPX', label: '标普500' },
  { id: 'INDEX.HK.HSI', label: '恒生' },
]

const items = ref<IndexQuote[]>([])
const loading = ref(true)

async function load() {
  if (props.quotes) {
    items.value = props.quotes
    loading.value = false
    return
  }
  loading.value = true
  try {
    const ids = INDICES.map((idx) => idx.id)
    const quotes = await marketApi.quotes(ids, prefs.displayCurrency).catch(() => [])
    const quoteMap = new Map(quotes.map((quote) => [quote.instrumentId, quote]))
    items.value = INDICES.map((idx) => ({
      id: idx.id,
      label: idx.label,
      quote: quoteMap.get(idx.id) ?? null,
    }))
  } finally {
    loading.value = false
  }
}

onMounted(load)

watch(() => props.quotes, (q) => {
  if (q) {
    items.value = q
    loading.value = false
  }
}, { immediate: true })

watch(() => prefs.displayCurrency, () => {
  if (!props.quotes) {
    load()
  }
})
</script>

<template>
  <div>
    <div class="mb-2">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ t('dashboard.macroIndicators') }}
      </span>
    </div>
    <div v-if="loading" class="grid grid-cols-2 gap-2">
      <div v-for="i in 6" :key="i" class="skeleton h-14 rounded-lg" />
    </div>
    <div v-else class="grid grid-cols-2 gap-2">
      <RouterLink
        v-for="item in items"
        :key="item.id"
        :to="{ name: 'instrument', params: { instrumentId: item.id } }"
        class="row-hover flex flex-col items-start rounded-lg bg-muted/30 px-3 py-2 text-left transition-colors"
      >
        <span class="truncate text-[10px] font-medium text-muted-foreground">{{ item.label }}</span>
        <div class="mt-0.5 flex items-baseline gap-1.5">
          <span class="text-sm font-semibold tabular-nums text-foreground">
            {{ item.quote?.last != null ? formatMoney(item.quote.last) : '—' }}
          </span>
          <span
            v-if="item.quote?.changePercent != null"
            class="flex items-center gap-0.5 text-[11px] font-medium tabular-nums"
            :class="trendClass(item.quote.changePercent)"
          >
            <TrendingUp v-if="item.quote.changePercent >= 0" class="size-3" />
            <TrendingDown v-else class="size-3" />
            {{ formatPercent(item.quote.changePercent) }}
          </span>
        </div>
      </RouterLink>
    </div>
  </div>
</template>
