<script setup lang="ts">
// Instrument detail page — Robinhood-style, no cards, clean sections.
import {computed, onMounted, ref, shallowRef, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRouter} from 'vue-router'
import {CalendarPlus, Info, Star} from 'lucide-vue-next'
import {marketApi, newsApi, portfolioApi} from '@/lib/services'
import type {BoardItem, Candle, FundConstituent, FundValuation, HoldingLot, Instrument, NewsItem, Position, Quote, TradingDay} from '@/lib/types'
import {formatMoney, formatNumber, formatPercent, formatSignedMoney, trendClass} from '@/lib/format'
import {pricedMoney, pricedNumber} from '@/lib/position-pricing'
import {usePrefsStore} from '@/stores/prefs'
import {dateRangeEndingToday, dateRangeEndingTodayByMonths} from '@/lib/dateRanges'
import PriceChart from '@/components/PriceChart.vue'
import GainLossCalendar from '@/components/GainLossCalendar.vue'
import NewsList from '@/components/NewsList.vue'
import InstrumentProfilePanel from '@/components/InstrumentProfilePanel.vue'
import TradeDialog from '@/components/TradeDialog.vue'
import TradeHistoryPanel from '@/components/trade-history/TradeHistoryPanel.vue'
import FundConstituentTable from '@/components/instrument/FundConstituentTable.vue'
import FundValuationPanel from '@/components/instrument/FundValuationPanel.vue'
import InstrumentPerformancePanel from '@/components/instrument/InstrumentPerformancePanel.vue'
import PositionLotsPanel from '@/components/instrument/PositionLotsPanel.vue'
import TechnicalIndicatorPanel from '@/components/instrument/TechnicalIndicatorPanel.vue'
import InvestmentPlanDialog from '@/components/portfolio/InvestmentPlanDialog.vue'
import {Button} from '@/components/ui/button'
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip'
import {Badge} from '@/components/ui/badge'

import {instrumentTypeKey, splitInstrumentId} from '@/lib/instrument'
import {useInstrumentCalendar} from '@/composables/useInstrumentCalendar'
import {useInstrumentTechnicalAnalysis} from '@/composables/useInstrumentTechnicalAnalysis'

const props = defineProps<{ instrumentId: string }>()
const router = useRouter()
const { t } = useI18n()
const prefs = usePrefsStore()

const STAT_CANDLE_DAYS = 60

const quote = ref<Quote | null>(null)
const instrument = ref<Instrument | null>(null)
const candles = ref<Candle[]>([])
const news = ref<NewsItem[]>([])
const position = ref<Position | null>(null)
const positionLots = ref<HoldingLot[]>([])
const showPositionLots = shallowRef(false)
const positionLotsLoading = shallowRef(false)
const {
  entries: calendarPoints,
  period: calendarPeriod,
  selectPeriod: selectCalendarPeriod,
  load: loadCalendar,
} = useInstrumentCalendar(() => props.instrumentId)
const loading = shallowRef(true)
const secondaryLoading = shallowRef(false)
const fundConstituents = ref<FundConstituent[]>([])
const fundValuation = ref<FundValuation | null>(null)
const boards = ref<BoardItem[]>([])
const tradingDay = ref<TradingDay | null>(null)
let loadToken = 0
let primaryPending = 0
let loadedInstrumentId = ''

// A fund is priced by NAV and has disclosed constituents, so it gets its own valuation and composition
// sections instead of the generic OHLCV statistics. Exchange-traded funds are typed ETF and
// off-exchange ones FUND, so both count here.
const isFund = computed(() => ['FUND', 'ETF'].includes(splitInstrumentId(props.instrumentId).type))
const isInvestmentPlanEligible = computed(() =>
  ['FUND', 'STOCK', 'ETF', 'BOND'].includes(splitInstrumentId(props.instrumentId).type),
)
const isTechnicalInstrument = computed(() => {
  const split = splitInstrumentId(props.instrumentId)
  return split.type === 'STOCK' && ['CN', 'HK', 'US'].includes(split.region)
})
const {
  snapshot: technicalAnalysis,
  loading: technicalLoading,
} = useInstrumentTechnicalAnalysis({
  instrumentId: () => props.instrumentId,
  currency: () => prefs.displayCurrency,
  enabled: isTechnicalInstrument,
})
const instrumentRegion = computed(() => instrument.value?.region || splitInstrumentId(props.instrumentId).region)

// Quotes carry no name; the instrument's display name comes from the instrument record.
const displayName = computed(() => instrument.value?.name ?? splitInstrumentId(props.instrumentId).code)

// Stocks covered by the canonical CN/US taxonomy expose boards directly. Funds and ETFs infer
// their boards from constituents.
const hasBoardConcept = computed(() => {
  const split = splitInstrumentId(props.instrumentId)
  return (split.type === 'STOCK' && ['CN', 'US'].includes(split.region))
    || split.type === 'FUND'
    || split.type === 'ETF'
})

const hasInstrumentContent = computed(() => instrument.value !== null || quote.value !== null)

// Keep the estimate visible when the dedicated valuation read is unavailable but the constituent
// response already contains enough live changes to calculate the same disclosed-weight estimate.
const displayFundValuation = computed<FundValuation | null>(() => {
  const base = fundValuation.value
  const publishedNav = base?.publishedNav ?? quote.value?.last
  if (!publishedNav || base?.selfEstimate != null) {
    return base
  }

  let weightedPercent = 0
  let coverage = 0
  for (const constituent of fundConstituents.value) {
    if (constituent.weightPercent <= 0 || constituent.changePercent == null) {
      continue
    }
    weightedPercent += constituent.weightPercent * constituent.changePercent
    coverage += constituent.weightPercent
  }
  if (coverage <= 0) {
    return base
  }

  const selfEstimatePercent = weightedPercent / 100
  return {
    navDate: base?.navDate ?? null,
    publishedNav,
    upstreamEstimate: base?.upstreamEstimate ?? null,
    upstreamEstimatePercent: base?.upstreamEstimatePercent ?? null,
    selfEstimate: {
      amount: publishedNav.amount * (1 + selfEstimatePercent / 100),
      currency: publishedNav.currency,
    },
    selfEstimatePercent,
    constituentCoverage: base?.constituentCoverage || coverage,
  }
})

function onCalendarPeriodChange(p: 'day' | 'week' | 'month' | 'year') {
  if (calendarPeriod.value === p) {
    return
  }
  selectCalendarPeriod(p)
  if (p === 'month' || p === 'year') {
    void loadCalendar(dateRangeEndingTodayByMonths(p === 'month' ? 12 : 120), p)
  }
}

const error = ref('')
const watchSaved = ref(false)

const showTradeDialog = ref(false)
const tradeSide = ref<'buy' | 'sell'>('buy')
const tradeHistoryRefreshKey = ref(0)
const showInvestmentPlanDialog = shallowRef(false)

function load() {
  const token = ++loadToken
  const instrumentChanged = loadedInstrumentId !== props.instrumentId
  loadedInstrumentId = props.instrumentId
  if (instrumentChanged) {
    resetInstrumentState()
  }
  error.value = ''
  watchSaved.value = false
  primaryPending = 3
  loading.value = !hasInstrumentContent.value
  void loadQuote(token)
  void loadInstrument(token)
  void loadPosition(token)
  void loadTradingDay(token)
  void loadInstrumentDetails(token)
}

function resetInstrumentState() {
  quote.value = null
  instrument.value = null
  candles.value = []
  news.value = []
  position.value = null
  positionLots.value = []
  showPositionLots.value = false
  positionLotsLoading.value = false
  fundConstituents.value = []
  fundValuation.value = null
  boards.value = []
  tradingDay.value = null
}

async function loadQuote(token: number) {
  try {
    const result = await marketApi.quote(props.instrumentId, prefs.displayCurrency)
    if (token !== loadToken) {
      return
    }
    quote.value = result
  } catch {
    if (token === loadToken) {
      quote.value = null
    }
  } finally {
    finishPrimaryLoad(token)
  }
}

async function loadInstrument(token: number) {
  try {
    const result = await marketApi.instrument(props.instrumentId)
    if (token !== loadToken) {
      return
    }
    instrument.value = result
    error.value = ''
    void loadTradingDay(token)
  } catch {
    if (token === loadToken) {
      instrument.value = null
    }
  } finally {
    finishPrimaryLoad(token)
  }
}

async function loadPosition(token: number) {
  try {
    await refreshPosition(token)
  } finally {
    finishPrimaryLoad(token)
  }
}

async function refreshPosition(token = loadToken) {
  try {
    const result = await portfolioApi.position(props.instrumentId)
    if (token !== loadToken) {
      return
    }
    position.value = result ?? null
    if (position.value == null) {
      positionLots.value = []
      showPositionLots.value = false
      return
    }
    if (showPositionLots.value) {
      await refreshPositionLots(token)
    }
  } catch {
    if (token === loadToken) {
      position.value = null
      positionLots.value = []
      showPositionLots.value = false
    }
  }
}

async function refreshPositionLots(token = loadToken) {
  positionLotsLoading.value = true
  try {
    const lots = await portfolioApi.positionLots(props.instrumentId).catch(() => [])
    if (token === loadToken) {
      positionLots.value = lots ?? []
    }
  } finally {
    if (token === loadToken) {
      positionLotsLoading.value = false
    }
  }
}

async function togglePositionLots() {
  showPositionLots.value = !showPositionLots.value
  if (showPositionLots.value && positionLots.value.length === 0) {
    await refreshPositionLots()
  }
}

async function loadInstrumentDetails(token: number) {
  secondaryLoading.value = true
  try {
    const [c, n, b] = await Promise.all([
        marketApi.candles(props.instrumentId, dateRangeEndingToday(STAT_CANDLE_DAYS)).catch(() => []),
      newsApi.byInstrument(props.instrumentId, 0, 8).then((page) => page.content).catch(() => []),
      marketApi.instrumentBoards(props.instrumentId).catch(() => []),
    ])
    if (token !== loadToken) {
      return
    }
    candles.value = c ?? []
    news.value = n ?? []
    boards.value = b ?? []
    // Calendar is loaded by GainLossCalendar's mount-time navigate emit, not here.
    await loadFund(token)
  } finally {
    if (token === loadToken) {
      secondaryLoading.value = false
    }
  }
}

async function loadTradingDay(token: number) {
  const region = instrumentRegion.value
  if (!region) {
    if (token === loadToken) {
      tradingDay.value = null
    }
    return
  }
  const result = await marketApi.tradingDay(region).catch(() => null)
  if (token === loadToken && instrumentRegion.value === region) {
    tradingDay.value = result
  }
}

async function loadFund(token = loadToken) {
  if (!isFund.value) {
    fundConstituents.value = []
    fundValuation.value = null
    return
  }
  const [constituents, valuation] = await Promise.all([
    marketApi.fundConstituents(props.instrumentId).catch(() => []),
    marketApi.fundValuation(props.instrumentId).catch(() => null),
  ])
  if (token !== loadToken) {
    return
  }
  fundConstituents.value = constituents ?? []
  fundValuation.value = valuation
}

function finishPrimaryLoad(token: number) {
  if (token === loadToken) {
    primaryPending -= 1
    if (primaryPending <= 0 || hasInstrumentContent.value) {
      loading.value = false
    }
    if (hasInstrumentContent.value) {
      error.value = ''
    } else if (primaryPending <= 0) {
      error.value = t('instrument.loadFailed')
    }
  }
}

async function addWatch() {
  try {
    await portfolioApi.addWatch(props.instrumentId)
    watchSaved.value = true
  } catch { /* Non-fatal */ }
}

function onCalendarNavigate(payload: { start: string; end: string }) {
  if (calendarPeriod.value === 'month' || calendarPeriod.value === 'year') {
    return
  }
  void loadCalendar(payload)
}

function openTrade(side: 'buy' | 'sell') {
  tradeSide.value = side
  showTradeDialog.value = true
}

async function onTradeSuccess() {
  tradeHistoryRefreshKey.value += 1
  await refreshPosition()
  if (!showPositionLots.value) {
    positionLots.value = []
  }
}

function openSymbol(instrumentId: string) {
  router.push({ name: 'instrument', params: { instrumentId } })
}

function openBoard(board: BoardItem) {
  router.push({ name: 'board', params: { boardId: board.id }, query: { name: board.name } })
}

const latestCandle = computed(() => candles.value.length ? candles.value[candles.value.length - 1] : null)

// Native currency of the quote/candles (defaults to USD when unknown).
const quoteCurrency = computed(() => quote.value?.last?.currency ?? 'USD')
const positionCurrency = computed(
  () => position.value?.lastPrice.currency ?? position.value?.costPrice.currency ?? quoteCurrency.value,
)

watch(() => props.instrumentId, load)
// Re-fetch when the display currency changes so prices/values reflect the new currency immediately.
watch(() => prefs.displayCurrency, load)
onMounted(load)
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">

    <!-- ═══ Content ═══ -->
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <p v-if="error" class="mb-4 text-sm text-destructive">{{ error }}</p>

      <div v-if="loading && !hasInstrumentContent" class="mb-6 space-y-6">
        <div class="mx-auto h-10 w-48 skeleton rounded" />
        <div class="mx-auto h-14 w-64 skeleton rounded" />
        <div class="skeleton h-[360px] rounded-xl" />
      </div>

      <template v-if="!loading || hasInstrumentContent">
        <div
          v-if="tradingDay && !tradingDay.isTradingDay"
          class="mb-4 rounded-lg border border-border/60 bg-muted/40 px-4 py-2 text-center text-sm text-muted-foreground"
        >
          {{ t('instrument.nonTradingDay', { date: tradingDay.lastTradingDay }) }}
        </div>

        <!-- ═══ Centered hero ═══ -->
        <div class="mb-8 text-center">
          <div class="flex items-center justify-center gap-2">
            <h1 class="font-display text-3xl font-bold tracking-tight text-foreground">{{ splitInstrumentId(instrumentId).code }}</h1>
            <button
              class="-ml-1 flex size-8 items-center justify-center rounded-full text-muted-foreground transition-colors hover:text-foreground"
              :class="{ 'text-primary': watchSaved }"
              @click="addWatch"
            >
              <Star class="size-5" :class="{ 'fill-primary text-primary': watchSaved }" />
            </button>
            <Badge v-if="splitInstrumentId(instrumentId).type" variant="secondary" class="text-xs">
              {{ t(instrumentTypeKey(splitInstrumentId(instrumentId).type)) }}
            </Badge>
          </div>
          <p class="mt-1 text-base text-muted-foreground">{{ displayName }}</p>
          <div class="mt-4 flex items-baseline justify-center gap-3">
            <span class="text-hero text-5xl text-foreground">{{ formatMoney(quote?.last, quoteCurrency) }}</span>
            <span class="text-xl font-semibold tabular-nums" :class="trendClass(quote?.changePercent)">
              {{ formatPercent(quote?.changePercent) }}
            </span>
          </div>
        </div>

        <!-- Chart (self-loads candles by period + range) -->
        <div class="mb-8">
          <PriceChart bare :instrument-id="instrumentId" :height="400" />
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
                  <span class="inline-flex items-center gap-1 text-sm text-muted-foreground">
                    {{ t('instrument.marketValue') }}
                    <Tooltip v-if="position.pricingStatus === 'QUOTE_UNAVAILABLE'">
                      <TooltipTrigger as-child>
                        <button type="button" class="inline-flex text-muted-foreground hover:text-foreground" :aria-label="t('instrument.quoteUnavailable')">
                          <Info class="size-3.5" />
                        </button>
                      </TooltipTrigger>
                      <TooltipContent>{{ t('instrument.quoteUnavailable') }}</TooltipContent>
                    </Tooltip>
                  </span>
                  <span class="text-sm font-semibold tabular-nums text-foreground">
                    {{ formatMoney(pricedMoney(position, position.marketValue), positionCurrency) }}
                  </span>
                </div>
                <div class="flex items-baseline justify-between">
                  <span class="text-sm text-muted-foreground">{{ t('instrument.pnl') }}</span>
                  <div class="flex items-baseline gap-2">
                    <span class="text-sm font-semibold tabular-nums" :class="trendClass(pricedMoney(position, position.total.profitLoss))">
                      {{ formatSignedMoney(pricedMoney(position, position.total.profitLoss), positionCurrency) }}
                    </span>
                    <span class="text-sm tabular-nums" :class="trendClass(pricedNumber(position, position.total.percent))">
                      {{ formatPercent(pricedNumber(position, position.total.percent)) }}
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
                </div>
              </div>

              <PositionLotsPanel
                v-if="position"
                class="mt-4"
                :lots="positionLots"
                :current-price="position.lastPrice"
                :expanded="showPositionLots"
                :loading="positionLotsLoading"
                @toggle="togglePositionLots"
              />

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

            <div v-if="isInvestmentPlanEligible" class="mt-4 border-t border-border/60 pt-4">
              <div class="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <div class="text-sm font-medium text-foreground">{{ t('portfolioPlans.setForInstrument') }}</div>
                  <p class="mt-1 text-xs text-muted-foreground">{{ t('portfolioPlans.instrumentHint') }}</p>
                </div>
                <Button variant="outline" size="sm" @click="showInvestmentPlanDialog = true">
                  <CalendarPlus class="size-4" />
                  {{ t('portfolioPlans.newPlan') }}
                </Button>
              </div>
            </div>

            <!-- Recent trades for this instrument -->
            <div class="mb-6">
              <TradeHistoryPanel
                :instrument-id="instrumentId"
                :title="t('tradeHistory.instrumentTitle')"
                :refresh-key="tradeHistoryRefreshKey"
              />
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
            <div v-else-if="secondaryLoading" class="skeleton h-24 rounded-lg" />

            <div class="mt-6">
              <InstrumentPerformancePanel :instrument-id="instrumentId" />
            </div>

            <div v-if="isTechnicalInstrument" class="mt-6">
              <TechnicalIndicatorPanel
                :analysis="technicalAnalysis"
                :loading="technicalLoading"
                :current-price="quote?.last?.amount"
              />
            </div>

            <!-- Boards this instrument belongs to -->
            <div v-if="hasBoardConcept" class="mt-6">
              <div class="mb-2">
                <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">{{ t('instrument.boards') }}</span>
              </div>
              <div v-if="boards.length" class="flex flex-wrap gap-2">
                <button v-for="b in boards" :key="b.id" @click="openBoard(b)">
                  <Badge variant="secondary" class="cursor-pointer hover:bg-secondary/80">{{ b.name }}</Badge>
                </button>
              </div>
              <p v-else-if="!secondaryLoading" class="text-sm text-muted-foreground">{{ t('instrument.noBoards') }}</p>
            </div>

            <div v-if="isFund" class="mt-6">
              <FundValuationPanel :valuation="displayFundValuation" :loading="secondaryLoading" />
            </div>

            <div v-if="isFund" class="mt-6">
              <FundConstituentTable
                :constituents="fundConstituents"
                :loading="secondaryLoading"
                @open-constituent="openSymbol"
              />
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
                @navigate="onCalendarNavigate"
                @update:period="onCalendarPeriodChange"
              />
            </div>
          </div>

          <!-- Right: Profiles + News -->
          <div class="space-y-6">
            <InstrumentProfilePanel :instrument-id="instrumentId" :fallback-currency="quoteCurrency" />
            <NewsList v-if="news.length" :items="news" />
          </div>
        </div>
      </template>
    </main>

    <!-- Trade dialog -->
    <TradeDialog
      v-model:open="showTradeDialog"
      :instrument-id="instrumentId"
      :instrument-name="displayName"
      :initial-side="tradeSide"
      :current-price="quote?.last?.amount"
      :current-currency="quote?.last?.currency"
      :max-sell-qty="position?.quantity"
      @success="onTradeSuccess"
    />

    <InvestmentPlanDialog
      v-if="isInvestmentPlanEligible"
      v-model:open="showInvestmentPlanDialog"
      :instrument-id="instrumentId"
      :initial-currency="prefs.displayCurrency"
    />

  </div>
</template>
