<script setup lang="ts">
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import {TrendingDown, TrendingUp} from 'lucide-vue-next'
import {Badge} from '@/components/ui/badge'
import {formatMoney, formatNumber} from '@/lib/format'
import {splitInstrumentId} from '@/lib/instrument'
import type {TradeView} from '@/lib/types'

const props = defineProps<{
  trades: TradeView[]
  loading?: boolean
  emptyText?: string
  showInstrument?: boolean
}>()

const { t } = useI18n()

const sortedTrades = computed(() => {
  return [...props.trades].sort((left, right) => right.tradedAt.localeCompare(left.tradedAt))
})

function instrumentCode(instrumentId: string): string {
  return splitInstrumentId(instrumentId).code
}

function instrumentType(instrumentId: string): string {
  return splitInstrumentId(instrumentId).type
}

function tradeAmount(trade: TradeView): string {
  return formatMoney(trade.amount)
}

function tradeQuantity(trade: TradeView): string {
  return trade.quantity == null ? '--' : formatNumber(trade.quantity, 2)
}

function tradePrice(trade: TradeView): string {
  return trade.price == null ? '--' : formatMoney(trade.price)
}

function directionKey(trade: TradeView): string {
  return trade.direction === 'BUY' ? 'trade.buy' : 'trade.sell'
}

function directionClass(trade: TradeView): string {
  return trade.direction === 'BUY' ? 'text-[var(--trend-up)]' : 'text-[var(--trend-down)]'
}

function tradeTime(trade: TradeView): string {
  return new Date(trade.tradedAt).toLocaleString(undefined, {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  })
}
</script>

<template>
  <div class="overflow-hidden rounded-lg border border-border/60">
    <div
      class="grid items-center gap-3 border-b border-border/60 bg-muted/30 px-3 py-2 text-[10px] font-medium uppercase tracking-wider text-muted-foreground"
      :class="showInstrument ? 'grid-cols-[1fr_auto_auto_auto]' : 'grid-cols-[auto_1fr_auto_auto]'"
    >
      <span v-if="showInstrument">{{ t('tradeHistory.instrument') }}</span>
      <span v-else>{{ t('tradeHistory.direction') }}</span>
      <span>{{ t('tradeHistory.date') }}</span>
      <span class="text-right">{{ t('tradeHistory.quantity') }}</span>
      <span class="text-right">{{ t('tradeHistory.amount') }}</span>
    </div>

    <div v-if="loading" class="space-y-2 px-3 py-3">
      <div v-for="row in 3" :key="row" class="h-10 skeleton rounded" />
    </div>

    <template v-else-if="sortedTrades.length">
      <div
        v-for="trade in sortedTrades"
        :key="trade.id"
        class="grid items-center gap-3 border-b border-border/40 px-3 py-2 last:border-b-0"
        :class="showInstrument ? 'grid-cols-[1fr_auto_auto_auto]' : 'grid-cols-[auto_1fr_auto_auto]'"
      >
        <div v-if="showInstrument" class="min-w-0">
          <div class="flex items-center gap-2">
            <span class="truncate text-sm font-medium text-foreground">{{ instrumentCode(trade.instrumentId) }}</span>
            <Badge v-if="instrumentType(trade.instrumentId)" variant="secondary" class="text-[10px]">
              {{ instrumentType(trade.instrumentId) }}
            </Badge>
          </div>
          <div class="flex items-center gap-1 text-xs font-medium tabular-nums" :class="directionClass(trade)">
            <TrendingUp v-if="trade.direction === 'BUY'" class="size-3" />
            <TrendingDown v-else class="size-3" />
            <span>{{ t(directionKey(trade)) }} · {{ trade.status }}</span>
          </div>
        </div>
        <div v-else class="min-w-0">
          <div class="flex items-center gap-1 text-sm font-semibold" :class="directionClass(trade)">
            <TrendingUp v-if="trade.direction === 'BUY'" class="size-4" />
            <TrendingDown v-else class="size-4" />
            <span>{{ t(directionKey(trade)) }}</span>
          </div>
          <div class="text-xs text-muted-foreground">{{ trade.status }}</div>
        </div>

        <div class="min-w-0">
          <div class="text-sm tabular-nums text-foreground">{{ tradeTime(trade) }}</div>
          <div class="text-xs tabular-nums text-muted-foreground">{{ tradePrice(trade) }}</div>
        </div>

        <span class="text-right text-sm tabular-nums text-foreground">{{ tradeQuantity(trade) }}</span>
        <span class="text-right text-sm font-semibold tabular-nums text-foreground">{{ tradeAmount(trade) }}</span>
      </div>
    </template>

    <p v-else class="px-3 py-6 text-center text-sm text-muted-foreground">
      {{ emptyText ?? t('tradeHistory.empty') }}
    </p>
  </div>
</template>
