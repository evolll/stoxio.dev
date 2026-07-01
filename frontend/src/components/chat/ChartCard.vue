<script setup lang="ts">
import {computed, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {Loader2} from 'lucide-vue-next'
import {marketApi} from '@/lib/services'
import type {Candle, Quote} from '@/lib/types'
import {formatMoney, formatPercent, trendClass} from '@/lib/format'
import {instrumentTypeKey, splitInstrumentId} from '@/lib/instrument'
import {usePrefsStore} from '@/stores/prefs'
import PriceChart from '@/components/PriceChart.vue'
import {Card, CardContent} from '@/components/ui/card'
import {Badge} from '@/components/ui/badge'

const props = defineProps<{
  instrumentId: string
  period: string
}>()

const emit = defineEmits<{ open: [instrumentId: string] }>()

const prefs = usePrefsStore()
const { t } = useI18n()
const candles = ref<Candle[]>([])
const quote = ref<Quote | null>(null)
const instrumentName = ref<string | null>(null)
const loading = ref(true)

const split = computed(() => splitInstrumentId(props.instrumentId))

async function fetchData() {
  loading.value = true
  const limit = periodToLimit(props.period)
  try {
    const [c, q, inst] = await Promise.all([
      marketApi.candles(props.instrumentId, limit).catch(() => [] as Candle[]),
      marketApi.quote(props.instrumentId, prefs.displayCurrency).catch(() => null),
      marketApi.instrument(props.instrumentId).catch(() => null),
    ])
    candles.value = c ?? []
    quote.value = q
    instrumentName.value = inst?.name ?? null
  } finally {
    loading.value = false
  }
}

function periodToLimit(period: string): number {
  switch ((period || '').toLowerCase()) {
    case '1w': case 'week': return 7
    case '1m': case 'month': return 30
    case '3m': return 90
    case '6m': return 180
    case '1y': case 'year': return 250
    default: return 30
  }
}

watch(() => [props.instrumentId, props.period], fetchData, { immediate: true })
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="space-y-2 py-3">
      <div class="flex items-start justify-between gap-2">
        <button
          class="flex min-w-0 items-center gap-2 text-left hover:underline"
          @click="emit('open', instrumentId)"
        >
          <span class="text-base font-bold">{{ split.code }}</span>
          <span v-if="instrumentName" class="truncate text-sm text-muted-foreground">{{ instrumentName }}</span>
          <Badge v-if="split.type" variant="outline" class="shrink-0 text-[10px]">
            {{ t(instrumentTypeKey(split.type)) }}
          </Badge>
        </button>
        <div class="flex shrink-0 items-center gap-2">
          <span
            v-if="quote"
            class="text-sm font-semibold tabular-nums"
            :class="trendClass(quote.changePercent)"
          >
            {{ formatMoney(quote.last) }} {{ formatPercent(quote.changePercent) }}
          </span>
          <Badge variant="secondary" class="text-[10px]">{{ period }}</Badge>
        </div>
      </div>
      <div v-if="loading" class="flex h-[180px] items-center justify-center">
        <Loader2 class="size-5 animate-spin text-muted-foreground" />
      </div>
      <PriceChart v-else bare :candles="candles" :height="180" />
      <div class="mt-1 text-right">
        <button
          class="text-xs text-muted-foreground transition-colors hover:text-primary"
          @click="emit('open', instrumentId)"
        >
          {{ t('chat.viewFullDetails') }} →
        </button>
      </div>
    </CardContent>
  </Card>
</template>
