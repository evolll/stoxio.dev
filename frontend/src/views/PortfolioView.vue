<script setup lang="ts">
// Portfolio detail page — Robinhood-style, no cards, clean sections.
import { computed, onMounted, ref, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { RouterLink, useRouter } from "vue-router";
import { ArrowUpRight } from "lucide-vue-next";
import { macroApi, marketApi, newsApi, portfolioApi } from "@/lib/services";
import type {
    BoardRankingItem,
    BoardRegion,
    Candle,
    MacroDataPoint,
    NewsItem,
    PortfolioCalendarEntry,
    PortfolioSummary,
    Position,
    Quote,
    WatchlistItem,
} from "@/lib/types";
import { formatMacroValue } from "@/lib/macro";
import { formatMoney, formatPercent, formatSignedMoney, trendClass } from "@/lib/format";
import { instrumentNameOrCode } from "@/lib/instrument";
import { CORE_INDEX_INSTRUMENT_IDS } from "@/lib/market-indices";
import { pricedMoney, pricedNumber } from "@/lib/position-pricing";
import type { IndexQuote } from "@/components/IndexBoard.vue";
import { usePrefsStore } from "@/stores/prefs";
import { dateRangeEndingToday } from "@/lib/dateRanges";
import GainLossCalendar from "@/components/GainLossCalendar.vue";
import IndexBoard from "@/components/IndexBoard.vue";
import StockListItem from "@/components/StockListItem.vue";
import NewsList from "@/components/NewsList.vue";
import TradeHistoryPanel from "@/components/trade-history/TradeHistoryPanel.vue";
import PortfolioPerformancePanel from "@/components/portfolio/PortfolioPerformancePanel.vue";
import PortfolioInvestmentPlansSection from "@/components/portfolio/PortfolioInvestmentPlansSection.vue";
import { usePortfolioPerformance } from "@/composables/usePortfolioPerformance";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";

const router = useRouter();
const { t } = useI18n();
const prefs = usePrefsStore();

const POSITION_CANDLE_DAYS = 30;

const summary = ref<PortfolioSummary | null>(null);
const positions = ref<Position[]>([]);

// Page-level P/L mode: today (single-day) vs total (overall).
const pnlMode = ref<"today" | "total">("today");

const summaryCurrency = computed(() => prefs.displayCurrency);
const {
    selectedWindow: performanceWindow,
    result: performanceResult,
    loading: performanceLoading,
    failed: performanceFailed,
    selectWindow: selectPerformanceWindow,
} = usePortfolioPerformance(summaryCurrency);
const watchlistItems = ref<WatchlistItem[]>([]);
const watchlistQuotes = ref<Map<string, Quote>>(new Map());
const positionCandles = ref<Map<string, Candle[]>>(new Map());
const news = ref<NewsItem[]>([]);
const macroPoints = ref<MacroDataPoint[]>([]);
const calendarEntries = ref<PortfolioCalendarEntry[]>([]);
const calendarPeriod = ref<"day" | "week" | "month" | "year">("day");
const loading = shallowRef(true);
const secondaryLoading = shallowRef(false);
const boardRankingLoading = shallowRef(false);
const error = shallowRef("");
const boardRanking = ref<BoardRankingItem[]>([]);
const boardRegion = shallowRef<BoardRegion>("CN");
const indexQuotes = ref<IndexQuote[]>([]);
let loadToken = 0;
let marketDetailsRequest = 0;
let boardRankingRequest = 0;
let primaryPending = 0;

const hasPortfolioContent = computed(
    () => summary.value !== null || positions.value.length > 0 || watchlistItems.value.length > 0,
);
function onCalendarPeriodChange(p: "day" | "week" | "month" | "year") {
    calendarPeriod.value = p;
}

function load() {
    const token = ++loadToken;
    error.value = "";
    primaryPending = 3;
    loading.value = !hasPortfolioContent.value;
    void loadSummary(token);
    void loadPositions(token);
    void loadWatchlist(token);
    void loadSupplemental(token);
}

async function loadSummary(token: number) {
    try {
        const result = await portfolioApi.summary();
        if (token !== loadToken) {
            return;
        }
        summary.value = result;
    } catch {
        if (token === loadToken) {
            summary.value = null;
        }
    } finally {
        finishPrimaryLoad(token);
    }
}

async function loadPositions(token: number) {
    try {
        const items = await portfolioApi.positions();
        if (token !== loadToken) {
            return;
        }
        positions.value = items ?? [];
        void loadMarketDetails(token);
    } catch {
        if (token === loadToken) {
            void loadMarketDetails(token);
        }
    } finally {
        finishPrimaryLoad(token);
    }
}

async function loadWatchlist(token: number) {
    try {
        const items = await portfolioApi.watchlist();
        if (token !== loadToken) {
            return;
        }
        watchlistItems.value = items ?? [];
        void loadMarketDetails(token);
    } catch {
        if (token === loadToken) {
            watchlistItems.value = [];
            void loadMarketDetails(token);
        }
    } finally {
        finishPrimaryLoad(token);
    }
}

async function loadSupplemental(token: number) {
    secondaryLoading.value = true;
    try {
        const [n, macro, ixQuotes] = await Promise.all([
            newsApi
                .byCategory("general", 0, 8)
                .then((page) => page.content)
                .catch(() => []),
            macroApi.latest("CN").catch(() => []),
            loadIndexQuotes(),
        ]);
        if (token !== loadToken) {
            return;
        }
        news.value = n ?? [];
        macroPoints.value = macro ?? [];
        indexQuotes.value = ixQuotes;
    } finally {
        if (token === loadToken) {
            secondaryLoading.value = false;
        }
    }
}

async function loadBoardRanking() {
    const request = ++boardRankingRequest;
    boardRankingLoading.value = true;
    const ranking = await marketApi.boardRanking(boardRegion.value, 10, "up").catch(() => []);
    if (request === boardRankingRequest) {
        boardRanking.value = ranking ?? [];
        boardRankingLoading.value = false;
    }
}

async function loadMarketDetails(token: number) {
    const request = ++marketDetailsRequest;
    const watchSymbols = watchlistItems.value.map((item) => item.instrumentId);
    const posSymbols = positions.value.map((item) => item.instrumentId);
    const quoteSymbols = watchSymbols.filter((symbol) => !posSymbols.includes(symbol));
    const candleSymbols = Array.from(new Set([...posSymbols, ...watchSymbols]));
    const candleRange = dateRangeEndingToday(POSITION_CANDLE_DAYS);

    const [quotes, candlesResults] = await Promise.all([
        quoteSymbols.length
            ? marketApi.quotes(quoteSymbols, prefs.displayCurrency).catch(() => [])
            : Promise.resolve([]),
        candleSymbols.length
            ? marketApi.candlesForInstruments(candleSymbols, candleRange).catch(() => [])
            : Promise.resolve([]),
    ]);

    if (token !== loadToken || request !== marketDetailsRequest) {
        return;
    }

    const qMap = new Map<string, Quote>();
    quotes.forEach((quote) => {
        qMap.set(quote.instrumentId, quote);
    });

    const cMap = new Map<string, Candle[]>();
    candlesResults.forEach((entry) => {
        cMap.set(entry.instrumentId, entry.candles ?? []);
    });

    watchlistQuotes.value = qMap;
    positionCandles.value = cMap;
}

function finishPrimaryLoad(token: number) {
    if (token === loadToken) {
        primaryPending -= 1;
        if (primaryPending <= 0 || hasPortfolioContent.value) {
            loading.value = false;
        }
        if (hasPortfolioContent.value) {
            error.value = "";
        } else if (primaryPending <= 0) {
            error.value = t("dashboard.loadFailed");
        }
    }
}

async function loadCalendar(start?: string, end?: string) {
    calendarEntries.value = await portfolioApi.calendar(calendarPeriod.value, start, end).catch(() => []);
}

async function loadIndexQuotes(): Promise<IndexQuote[]> {
    const ids = [...CORE_INDEX_INSTRUMENT_IDS];
    const [quotes, instruments] = await Promise.all([
        marketApi.quotes(ids, prefs.displayCurrency).catch(() => []),
        marketApi.instruments(ids).catch(() => []),
    ]);
    const quoteMap = new Map(quotes.map((quote) => [quote.instrumentId, quote]));
    const instrumentMap = new Map(instruments.map((instrument) => [instrument.id, instrument]));
    return ids.map((id) => ({
        id,
        label: instrumentNameOrCode(id, instrumentMap.get(id)?.name),
        quote: quoteMap.get(id) ?? null,
    }));
}

function openSymbol(instrumentId: string) {
    router.push({ name: "instrument", params: { instrumentId } });
}

function openBoard(board: BoardRankingItem) {
    router.push({
        name: "board",
        params: { boardId: board.id },
        query: { name: board.name, region: board.region },
    });
}

// Re-fetch when the display currency changes so prices/values reflect the new currency immediately.
watch(() => prefs.displayCurrency, load);
watch(boardRegion, loadBoardRanking);
onMounted(() => {
    load();
    void loadBoardRanking();
});
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">
    <!-- ═══ Content ═══ -->
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <p v-if="error" class="mb-4 text-sm text-destructive">{{ error }}</p>

      <div v-if="loading && !hasPortfolioContent" class="mb-6 space-y-6">
        <div class="mx-auto h-10 w-48 skeleton rounded" />
        <div class="mx-auto h-12 w-64 skeleton rounded" />
        <div class="skeleton h-[280px] rounded-xl" />
      </div>

      <template v-if="!loading || hasPortfolioContent">
        <!-- ═══ Centered hero ═══ -->
        <div class="mb-8 text-center">
          <h1 class="font-display text-2xl font-bold tracking-tight text-foreground">
            {{ t("dashboard.title") }}
          </h1>
          <div class="mt-4 text-hero text-5xl text-foreground">
            {{ formatMoney(summary?.totalValue, summaryCurrency) }}
          </div>
          <div class="mt-2 flex items-baseline justify-center gap-2">
            <span
              class="text-xl font-semibold tabular-nums"
              :class="trendClass(pnlMode === 'today' ? summary?.today?.profitLoss : summary?.total?.profitLoss)"
            >
              {{
                formatSignedMoney(
                  pnlMode === "today" ? summary?.today?.profitLoss : summary?.total?.profitLoss,
                  summaryCurrency,
                )
              }}
            </span>
            <span
              class="text-base font-medium tabular-nums"
              :class="trendClass(pnlMode === 'today' ? summary?.today?.percent : summary?.total?.percent)"
            >
              {{ formatPercent(pnlMode === "today" ? summary?.today?.percent : summary?.total?.percent) }}
            </span>
          </div>
          <!-- Page-level today/total toggle -->
          <div class="mt-3 flex items-center justify-center">
            <div class="flex items-center rounded-md bg-muted/50 p-0.5">
              <button
                class="rounded px-3 py-1 text-xs font-medium transition-colors"
                :class="pnlMode === 'today' ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground'"
                @click="pnlMode = 'today'"
              >
                {{ t("common.today") }}
              </button>
              <button
                class="rounded px-3 py-1 text-xs font-medium transition-colors"
                :class="pnlMode === 'total' ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground'"
                @click="pnlMode = 'total'"
              >
                {{ t("common.total") }}
              </button>
            </div>
          </div>
          <p class="mt-1 text-xs text-muted-foreground">{{ summaryCurrency }}</p>
        </div>

        <PortfolioPerformancePanel
          :result="performanceResult"
          :selected-window="performanceWindow"
          :loading="performanceLoading"
          :failed="performanceFailed"
          @select-window="selectPerformanceWindow"
        />

        <!-- P/L Calendar -->
        <div v-if="positions.length" class="mb-8">
          <div class="mb-2">
            <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
              {{ t("portfolio.calendar") }}
            </span>
          </div>
          <GainLossCalendar
            :entries="calendarEntries"
            :currency="summaryCurrency"
            @navigate="loadCalendar($event.start, $event.end)"
            @update:period="onCalendarPeriodChange"
          />
        </div>

        <!-- Market indices -->
        <div class="mb-8">
          <IndexBoard v-if="indexQuotes.length" :quotes="indexQuotes" />
          <div v-else-if="secondaryLoading">
            <div class="mb-2 h-4 w-32 skeleton rounded" />
            <div class="grid grid-cols-2 gap-2">
              <div v-for="i in 6" :key="i" class="skeleton h-14 rounded-lg" />
            </div>
          </div>
        </div>

        <!-- Macro indicators -->
        <div v-if="macroPoints.length" class="mb-8">
          <div class="mb-2 flex items-center justify-between">
            <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
              {{ t("dashboard.macroIndicators") }}
            </span>
            <RouterLink
              :to="{ name: 'macro' }"
              class="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
            >
              {{ t("dashboard.viewMacro") }}
              <ArrowUpRight class="size-3" />
            </RouterLink>
          </div>
          <div class="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
            <div v-for="mp in macroPoints" :key="mp.indicator" class="rounded-lg bg-muted/30 px-3 py-2.5">
              <div class="truncate text-[10px] font-medium uppercase tracking-wider text-muted-foreground">
                {{ t(`macro.indicators.${mp.indicator}`) }}
              </div>
              <div class="mt-0.5 text-base font-semibold tabular-nums text-foreground">
                {{ formatMacroValue(mp) }}
              </div>
              <div class="text-[10px] text-muted-foreground">{{ mp.date }}</div>
            </div>
          </div>
        </div>

        <!-- Board movers: top boards by latest stored day change; click through to the board page. -->
        <div class="mb-8">
          <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
            <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
              {{ t("dashboard.boardRanking") }}
            </span>
            <Tabs v-model="boardRegion">
              <TabsList class="h-8">
                <TabsTrigger
                  v-for="region in ['CN', 'US', 'HK', 'GLOBAL'] as BoardRegion[]"
                  :key="region"
                  :value="region"
                  class="text-xs"
                >
                  {{ t(`board.region.${region}`) }}
                </TabsTrigger>
              </TabsList>
            </Tabs>
          </div>
          <div v-if="boardRankingLoading" class="grid gap-2 sm:grid-cols-2">
            <div v-for="index in 4" :key="index" class="skeleton h-[62px] rounded-lg" />
          </div>
          <div v-else-if="boardRanking.length" class="grid gap-2 sm:grid-cols-2">
            <button
              v-for="b in boardRanking"
              :key="b.id"
              class="flex items-center justify-between rounded-lg border border-border/60 px-3 py-2 text-left row-hover"
              @click="openBoard(b)"
            >
              <div class="min-w-0">
                <div class="truncate text-base font-medium text-foreground">{{ b.name }}</div>
                <div class="text-xs text-muted-foreground">{{ t(`board.region.${b.region}`) }} · {{ b.date }}</div>
              </div>
              <span class="text-sm font-semibold tabular-nums" :class="trendClass(b.changePercent)">
                {{ formatPercent(b.changePercent) }}
              </span>
            </button>
          </div>
          <p
            v-else
            class="rounded-lg border border-dashed border-border/60 py-6 text-center text-sm text-muted-foreground"
          >
            {{ t("dashboard.noBoardRanking") }}
          </p>
        </div>

        <!-- Positions + Watchlist: 2-column on wide screens -->
        <div class="mb-8 grid gap-8 lg:grid-cols-2">
          <!-- Positions -->
          <div>
            <div class="mb-2 flex items-center justify-between">
              <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                {{ t("dashboard.positions") }}
              </span>
              <span class="text-[11px] tabular-nums text-muted-foreground">{{ positions.length }}</span>
            </div>
            <div v-if="positions.length">
              <StockListItem
                v-for="pos in positions"
                :key="pos.instrumentId"
                :instrument-id="pos.instrumentId"
                :name="pos.name"
                :price="pricedMoney(pos, pos.lastPrice)"
                :change-percent="pricedNumber(pos, pos.today.percent)"
                :candles="positionCandles.get(pos.instrumentId)"
                :quantity="pos.quantity"
                :market-value="pricedMoney(pos, pos.marketValue)"
                :profit-loss="pricedMoney(pos, pos.total.profitLoss)"
                :profit-loss-percent="pricedNumber(pos, pos.total.percent)"
                :pnl-mode="pnlMode"
                @click="openSymbol(pos.instrumentId)"
              />
            </div>
            <p v-else class="py-6 text-center text-sm text-muted-foreground">
              {{ t("dashboard.noPositions") }}
            </p>
          </div>

          <!-- Watchlist -->
          <div>
            <div class="mb-2 flex items-center justify-between">
              <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                {{ t("dashboard.watchlist") }}
              </span>
              <span class="text-[11px] tabular-nums text-muted-foreground">{{ watchlistItems.length }}</span>
            </div>
            <div v-if="watchlistItems.length">
              <StockListItem
                v-for="item in watchlistItems"
                :key="item.instrumentId"
                :instrument-id="item.instrumentId"
                :name="item.name ?? undefined"
                :price="watchlistQuotes.get(item.instrumentId)?.last"
                :change-percent="watchlistQuotes.get(item.instrumentId)?.changePercent"
                @click="openSymbol(item.instrumentId)"
              />
            </div>
            <p v-else class="py-6 text-center text-sm text-muted-foreground">
              {{ t("dashboard.emptyWatchlist") }}
            </p>
          </div>
        </div>

        <PortfolioInvestmentPlansSection :initial-currency="summaryCurrency" />

        <!-- Recent trades + news -->
        <div class="mb-8 grid gap-8 2xl:grid-cols-[minmax(48rem,1.5fr)_minmax(22rem,0.7fr)]">
          <TradeHistoryPanel :title="t('tradeHistory.portfolioTitle')" />
          <NewsList
            :items="news"
            :title="t('dashboard.latestNews')"
            :more-to="{ name: 'news' }"
            :more-label="t('common.viewMore')"
            :empty-text="t('dashboard.noNews')"
          />
        </div>
      </template>
    </main>
  </div>
</template>
