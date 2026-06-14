<script setup lang="ts">
import { ref, watch, computed } from 'vue'
import { Loader2 } from 'lucide-vue-next'
import { marketApi } from '@/lib/services'
import type { Candle } from '@/lib/types'
import { formatMoney } from '@/lib/format'
import { splitInstrumentId } from '@/lib/instrument'
import PriceChart from '@/components/PriceChart.vue'
import { Card, CardContent } from '@/components/ui/card'
import { Badge } from '@/components/ui/badge'

const props = defineProps<{
  instrumentId: string
  period: string
}>()

const emit = defineEmits<{ open: [instrumentId: string] }>()

const candles = ref<Candle[]>([])
const loading = ref(true)

const split = computed(() => splitInstrumentId(props.instrumentId))
const latestPrice = computed(() =>
  candles.value.length ? candles.value[candles.value.length - 1].close : null,
)
const priceChange = computed(() => {
  if (candles.value.length < 2) return null
  const first = candles.value[0].close
  const last = candles.value[candles.value.length - 1].close
  return last >= first ? 'up' : 'down'
})

async function fetchData() {
  loading.value = true
  const limit = periodToLimit(props.period)
  try {
    candles.value = (await marketApi.candles(props.instrumentId, limit)) ?? []
  } catch {
    candles.value = []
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

watch(() => props.instrumentId, fetchData)
fetchData()
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="space-y-2 py-3">
      <div class="flex items-center justify-between">
        <div class="flex items-center gap-2">
          <span class="text-base font-bold">{{ split.code }}</span>
          <Badge v-if="split.type" variant="outline" class="text-[10px]">{{ split.type }}</Badge>
          <span
            v-if="latestPrice != null"
            class="text-sm font-medium tabular-nums"
            :class="priceChange === 'up' ? 'text-[var(--trend-up)]' : 'text-[var(--trend-down)]'"
          >
            {{ formatMoney(latestPrice) }}
          </span>
        </div>
        <Badge variant="secondary" class="text-[10px]">{{ period }}</Badge>
      </div>
      <div v-if="loading" class="flex h-[180px] items-center justify-center">
        <Loader2 class="size-5 animate-spin text-muted-foreground" />
      </div>
      <PriceChart v-else :candles="candles" :height="180" />
      <div class="mt-1 text-right">
        <button
          class="text-xs text-muted-foreground hover:text-primary transition-colors"
          @click="emit('open', instrumentId)"
        >
          Open detail →
        </button>
      </div>
    </CardContent>
  </Card>
</template>
