<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { marketApi, newsApi } from '@/lib/services'
import type { Candle, Quote, NewsItem } from '@/lib/types'
import { formatMoney, formatPercent, trendClass } from '@/lib/format'
import { splitInstrumentId } from '@/lib/instrument'
import { usePrefsStore } from '@/stores/prefs'
import PriceChart from '@/components/PriceChart.vue'
import { Card, CardContent } from '@/components/ui/card'
import { Badge } from '@/components/ui/badge'

const props = defineProps<{
  instrumentId: string
}>()

const emit = defineEmits<{ open: [instrumentId: string] }>()

const { t } = useI18n()
const prefs = usePrefsStore()
const split = computed(() => splitInstrumentId(props.instrumentId))
const quote = ref<Quote | null>(null)
const candles = ref<Candle[]>([])
const news = ref<NewsItem[]>([])
const loading = ref(true)

onMounted(async () => {
  try {
    const [q, c, n] = await Promise.all([
      marketApi.quote(props.instrumentId, prefs.displayCurrency).catch(() => null),
      marketApi.candles(props.instrumentId, 30).catch(() => []),
      newsApi.bySymbol(props.instrumentId, 4).catch(() => []),
    ])
    quote.value = q
    candles.value = c ?? []
    news.value = n ?? []
  } catch {
    // Non-fatal
  } finally {
    loading.value = false
  }
})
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
            <button class="flex items-center gap-1.5 text-lg font-bold hover:underline" @click="emit('open', instrumentId)">
              {{ split.code }}
              <Badge v-if="split.type" variant="secondary" class="text-[10px]">{{ split.type }}</Badge>
            </button>
            <div class="text-sm text-muted-foreground">{{ quote?.name ?? '—' }}</div>
          </div>
          <div class="text-right">
            <div class="text-hero text-xl text-foreground">{{ formatMoney(quote?.last) }}</div>
            <div class="text-sm font-semibold tabular-nums" :class="trendClass(quote?.changePercent)">
              {{ formatPercent(quote?.changePercent) }}
            </div>
          </div>
        </div>
        <!-- Chart -->
        <PriceChart :candles="candles" :height="200" />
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
          <button
            class="text-xs text-muted-foreground hover:text-primary transition-colors"
            @click="emit('open', instrumentId)"
          >
            {{ t('chat.viewFullDetails') }} →
          </button>
        </div>
      </template>
    </CardContent>
  </Card>
</template>
