<script setup lang="ts">
// Instrument detail page — Robinhood-style, no cards, clean sections.
import { onMounted, ref, computed, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { Star, Sparkles } from 'lucide-vue-next'
import { marketApi, newsApi, portfolioApi } from '@/lib/services'
import type { Candle, NewsItem, Quote, Position, CalendarPoint, FundHolding, FundValuation, BoardItem } from '@/lib/types'
import { formatMoney, formatPercent, formatNumber, formatSignedMoney, trendClass } from '@/lib/format'
import { usePrefsStore } from '@/stores/prefs'
import { useChatStore } from '@/stores/chat'
import PriceChart from '@/components/PriceChart.vue'
import GainLossCalendar from '@/components/GainLossCalendar.vue'
import NewsList from '@/components/NewsList.vue'
import TradeDialog from '@/components/TradeDialog.vue'
import { Button } from '@/components/ui/button'
import {
  Dialog, DialogContent, DialogDescription, DialogFooter,
  DialogHeader, DialogTitle,
} from '@/components/ui/dialog'
import { Badge } from '@/components/ui/badge'

import { splitInstrumentId } from '@/lib/instrument'

const props = defineProps<{ instrumentId: string }>()
const router = useRouter()
const { t } = useI18n()
const prefs = usePrefsStore()
const chat = useChatStore()

const quote = ref<Quote | null>(null)
const candles = ref<Candle[]>([])
const news = ref<NewsItem[]>([])
const position = ref<Position | null>(null)
const calendarPoints = ref<CalendarPoint[]>([])
const calendarPeriod = ref<'day' | 'week' | 'month' | 'year'>('day')
const loading = ref(false)
const fundHoldings = ref<FundHolding[]>([])
const fundValuation = ref<FundValuation | null>(null)
const boards = ref<BoardItem[]>([])

// A fund is priced by NAV and has disclosed constituents, so it gets its own valuation and holdings
// sections instead of the generic OHLCV statistics.
const isFund = computed(() => splitInstrumentId(props.instrumentId).type === 'FUND')

function onCalendarPeriodChange(p: 'day' | 'week' | 'month' | 'year') {
  calendarPeriod.value = p
  loadCalendar()
}
const error = ref('')
const watchSaved = ref(false)

const showTradeDialog = ref(false)
const showRemoveDialog = ref(false)
const tradeSide = ref<'buy' | 'sell'>('buy')

async function load() {
  loading.value = true
  error.value = ''
  watchSaved.value = false
  try {
    const [q, c, n, positions, cal, b] = await Promise.all([
      marketApi.quote(props.instrumentId, prefs.displayCurrency).catch(() => null),
      marketApi.candles(props.instrumentId, 60).catch(() => []),
      newsApi.bySymbol(props.instrumentId, 8).catch(() => []),
      portfolioApi.positions().catch(() => []),
      marketApi.calendar(props.instrumentId, 90, calendarPeriod.value).catch(() => []),
      marketApi.instrumentBoards(props.instrumentId).catch(() => []),
    ])
    quote.value = q
    candles.value = c ?? []
    news.value = n ?? []
    position.value = positions?.find((p) => p.instrumentId === props.instrumentId) ?? null
    calendarPoints.value = cal ?? []
    boards.value = b ?? []
    await loadFund()
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('instrument.loadFailed')
  } finally {
    loading.value = false
  }
}

async function loadFund() {
  if (!isFund.value) {
    fundHoldings.value = []
    fundValuation.value = null
    return
  }
  const code = splitInstrumentId(props.instrumentId).code
  const [holdings, valuation] = await Promise.all([
    marketApi.fundHoldings(code).catch(() => []),
    marketApi.fundValuation(code).catch(() => null),
  ])
  fundHoldings.value = holdings ?? []
  fundValuation.value = valuation
}

async function addWatch() {
  try {
    await portfolioApi.addWatch(props.instrumentId)
    watchSaved.value = true
  } catch { /* Non-fatal */ }
}

async function loadCalendar() {
  const limit = 120
  calendarPoints.value = await marketApi.calendar(props.instrumentId, limit, calendarPeriod.value).catch(() => [])
}

function openTrade(side: 'buy' | 'sell') {
  tradeSide.value = side
  showTradeDialog.value = true
}

async function confirmRemove() {
  try {
    await portfolioApi.removeHoldings(props.instrumentId)
    showRemoveDialog.value = false
    await load()
  } catch { /* Non-fatal */ }
}

function askAdvisor() {
  const name = quote.value?.name ?? props.instrumentId
  const context = `${name} (${props.instrumentId})`
  chat.submit(t('instrument.analyzePrompt', { name }), context)
  router.push({ name: 'agent' })
}

function openSymbol(instrumentId: string) {
  router.push({ name: 'instrument', params: { instrumentId } })
}

const latestCandle = computed(() => candles.value.length ? candles.value[candles.value.length - 1] : null)

// Native currency of the quote/candles (defaults to USD when unknown).
const quoteCurrency = computed(() => quote.value?.last?.currency ?? 'USD')
const positionCurrency = computed(
  () => position.value?.lastPrice?.currency ?? quoteCurrency.value,
)

watch(() => props.instrumentId, load)
onMounted(load)
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">

    <!-- ═══ Content ═══ -->
    <main class="px-6 py-6 pb-24 lg:px-12">
      <p v-if="error" class="mb-4 text-sm text-destructive">{{ error }}</p>

      <div v-if="loading" class="space-y-6">
        <div class="mx-auto h-10 w-48 skeleton rounded" />
        <div class="mx-auto h-14 w-64 skeleton rounded" />
        <div class="skeleton h-[360px] rounded-xl" />
      </div>

      <template v-else>
        <!-- ═══ Centered hero ═══ -->
        <div class="mb-8 text-center">
          <div class="flex items-center justify-center gap-2">
            <h1 class="font-display text-3xl font-bold tracking-tight text-foreground">{{ splitInstrumentId(instrumentId).code }}</h1>
            <Badge v-if="splitInstrumentId(instrumentId).type" variant="secondary" class="text-xs">{{ splitInstrumentId(instrumentId).type }}</Badge>
            <Button variant="ghost" size="icon-sm" :disabled="watchSaved" @click="addWatch">
              <Star class="size-5" :class="{ 'fill-primary text-primary': watchSaved }" />
            </Button>
            <Button variant="ghost" size="icon-sm" :title="t('instrument.askAi')" @click="askAdvisor">
              <Sparkles class="size-5" />
            </Button>
          </div>
          <p class="mt-1 text-base text-muted-foreground">{{ quote?.name ?? '—' }}</p>
          <div class="mt-4 flex items-baseline justify-center gap-3">
            <span class="text-hero text-5xl text-foreground">{{ formatMoney(quote?.last, quoteCurrency) }}</span>
            <span class="text-xl font-semibold tabular-nums" :class="trendClass(quote?.changePercent)">
              {{ formatPercent(quote?.changePercent) }}
            </span>
          </div>
        </div>

        <!-- Chart (self-loads candles by period + range) -->
        <div class="mb-8">
          <PriceChart :symbol="instrumentId" :height="400" />
        </div>

        <!-- Position + Stats + News: 2-column on wide screens -->
        <div class="mb-8 grid gap-8 lg:grid-cols-2">
          <!-- Left: Position + Stats + Add holding -->
          <div>
            <!-- Position -->
            <div class="mb-6">
              <div class="mb-2">
                <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">{{ t('instrument.yourPosition') }}</span>
              </div>

              <!-- Has position -->
              <div v-if="position" class="space-y-1.5 rounded-xl bg-muted/40 px-4 py-3">
                <div class="flex items-baseline justify-between">
                  <span class="text-sm text-muted-foreground">
                    {{ formatNumber(position.quantity, 0) }} {{ t('instrument.shares') }} · {{ t('instrument.avgCost') }} {{ formatMoney(position.costPrice, positionCurrency) }}
                  </span>
                </div>
                <div class="flex items-baseline justify-between">
                  <span class="text-sm text-muted-foreground">{{ t('instrument.marketValue') }}</span>
                  <span class="text-sm font-semibold tabular-nums text-foreground">{{ formatMoney(position.marketValue, positionCurrency) }}</span>
                </div>
                <div class="flex items-baseline justify-between">
                  <span class="text-sm text-muted-foreground">{{ t('instrument.pnl') }}</span>
                  <div class="flex items-baseline gap-2">
                    <span class="text-sm font-semibold tabular-nums" :class="trendClass(position.total?.profitLoss)">
                      {{ formatSignedMoney(position.total?.profitLoss, positionCurrency) }}
                    </span>
                    <span class="text-sm tabular-nums" :class="trendClass(position.total?.percent)">
                      {{ formatPercent(position.total?.percent) }}
                    </span>
                  </div>
                </div>
                <div class="flex gap-2 pt-1">
                  <Button variant="outline" size="sm" @click="openTrade('buy')">
                    {{ t('instrument.buy') }}
                  </Button>
                  <Button variant="outline" size="sm" @click="openTrade('sell')">
                    {{ t('instrument.sell') }}
                  </Button>
                  <Button variant="ghost" size="sm" class="text-destructive" @click="showRemoveDialog = true">
                    {{ t('instrument.remove') }}
                  </Button>
                </div>
              </div>

              <!-- No position -->
              <div v-else>
                <p class="text-sm text-muted-foreground">{{ t('instrument.noPosition') }}</p>
                <div class="mt-2">
                  <Button variant="default" size="sm" @click="openTrade('buy')">
                    {{ t('instrument.buy') }}
                  </Button>
                </div>
              </div>
            </div>


            <!-- Stats -->
            <div v-if="latestCandle">
              <div class="mb-2">
                <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">{{ t('instrument.statistics') }}</span>
              </div>
              <div class="grid grid-cols-2 gap-4">
                <div v-for="stat in [
                  { label: t('instrument.open'), value: formatMoney(latestCandle.open, quoteCurrency) },
                  { label: t('instrument.high'), value: formatMoney(latestCandle.high, quoteCurrency) },
                  { label: t('instrument.low'), value: formatMoney(latestCandle.low, quoteCurrency) },
                  { label: t('instrument.volume'), value: formatNumber(latestCandle.volume, 0) },
                ]" :key="stat.label">
                  <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ stat.label }}</div>
                  <div class="mt-0.5 text-sm font-semibold tabular-nums text-foreground">{{ stat.value }}</div>
                </div>
              </div>
            </div>

            <!-- Boards this instrument belongs to -->
            <div v-if="boards.length" class="mt-6">
              <div class="mb-2">
                <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">{{ t('instrument.boards') }}</span>
              </div>
              <div class="flex flex-wrap gap-2">
                <Badge v-for="b in boards" :key="b.id" variant="secondary">{{ b.name }}</Badge>
              </div>
            </div>

            <!-- Fund valuation: official NAV/estimate vs self-computed constituent estimate -->
            <div v-if="isFund && fundValuation" class="mt-6">
              <div class="mb-2">
                <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">{{ t('instrument.fund.valuation') }}</span>
              </div>
              <div class="space-y-1.5 rounded-xl bg-muted/40 px-4 py-3">
                <div class="flex items-baseline justify-between">
                  <span class="text-sm text-muted-foreground">
                    {{ t('instrument.fund.nav') }}<template v-if="fundValuation.navDate"> · {{ fundValuation.navDate }}</template>
                  </span>
                  <span class="text-sm font-semibold tabular-nums text-foreground">{{ formatMoney(fundValuation.officialNav) }}</span>
                </div>
                <div v-if="fundValuation.officialEstimate" class="flex items-baseline justify-between">
                  <span class="text-sm text-muted-foreground">{{ t('instrument.fund.officialEstimate') }}</span>
                  <div class="flex items-baseline gap-2">
                    <span class="text-sm font-semibold tabular-nums text-foreground">{{ formatMoney(fundValuation.officialEstimate) }}</span>
                    <span class="text-sm tabular-nums" :class="trendClass(fundValuation.officialEstimatePercent)">{{ formatPercent(fundValuation.officialEstimatePercent) }}</span>
                  </div>
                </div>
                <div v-if="fundValuation.selfEstimate" class="flex items-baseline justify-between">
                  <span class="text-sm text-muted-foreground">{{ t('instrument.fund.selfEstimate') }}</span>
                  <div class="flex items-baseline gap-2">
                    <span class="text-sm font-semibold tabular-nums text-foreground">{{ formatMoney(fundValuation.selfEstimate) }}</span>
                    <span class="text-sm tabular-nums" :class="trendClass(fundValuation.selfEstimatePercent)">{{ formatPercent(fundValuation.selfEstimatePercent) }}</span>
                  </div>
                </div>
                <p v-if="fundValuation.selfEstimate" class="text-[10px] text-muted-foreground">
                  {{ t('instrument.fund.coverage', { percent: formatNumber(fundValuation.constituentCoverage, 1) }) }}
                </p>
              </div>
            </div>

            <!-- Fund constituents: latest disclosed holdings -->
            <div v-if="isFund && fundHoldings.length" class="mt-6">
              <div class="mb-2 flex items-center justify-between">
                <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">{{ t('instrument.fund.holdings') }}</span>
                <span class="text-[11px] text-muted-foreground">{{ fundHoldings[0].quarter }}</span>
              </div>
              <button
                v-for="h in fundHoldings"
                :key="h.instrumentId"
                class="flex w-full items-center justify-between rounded-lg border border-border/60 px-3 py-2 text-left row-hover"
                @click="openSymbol(h.instrumentId)"
              >
                <div class="min-w-0">
                  <div class="truncate text-base font-medium text-foreground">{{ h.name }}</div>
                  <div class="text-xs text-muted-foreground">{{ h.code }}</div>
                </div>
                <span class="text-sm font-semibold tabular-nums text-foreground">{{ formatNumber(h.weightPercent, 2) }}%</span>
              </button>
            </div>

            <!-- Gain/Loss Calendar -->
            <div class="mt-6">
              <div class="mb-2">
                <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                  {{ t('portfolio.calendar') }}
                </span>
              </div>
              <GainLossCalendar
                :entries="calendarPoints"
                :currency="quoteCurrency"
                @navigate="loadCalendar()"
                @update:period="onCalendarPeriodChange"
              />
            </div>
          </div>

          <!-- Right: News -->
          <NewsList v-if="news.length" :items="news" />
        </div>
      </template>
    </main>

    <!-- Trade dialog -->
    <TradeDialog
      v-model:open="showTradeDialog"
      :symbol="instrumentId"
      :symbol-name="quote?.name"
      :initial-side="tradeSide"
      :current-price="quote?.last?.amount"
      :current-currency="quote?.last?.currency"
      :max-sell-qty="position?.quantity"
      @success="load"
    />

    <!-- Remove holding confirmation dialog -->
    <Dialog v-model:open="showRemoveDialog">
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{{ t('instrument.removeHolding') }}</DialogTitle>
          <DialogDescription>{{ t('instrument.removeHoldingConfirm') }}</DialogDescription>
        </DialogHeader>
        <DialogFooter>
          <Button variant="ghost" @click="showRemoveDialog = false">{{ t('common.cancel') }}</Button>
          <Button variant="destructive" @click="confirmRemove">{{ t('common.confirm') }}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  </div>
</template>
