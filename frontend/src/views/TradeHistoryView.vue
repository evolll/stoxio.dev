<script setup lang="ts">
import { computed, ref, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useRoute, useRouter } from "vue-router";
import { ArrowLeft, ChevronLeft, ChevronRight, Loader2 } from "lucide-vue-next";
import DateTimePicker from "@/components/DateTimePicker.vue";
import TradeHistoryList from "@/components/trade-history/TradeHistoryList.vue";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { marketApi, portfolioApi } from "@/lib/services";
import { instrumentTypeKey, splitInstrumentId } from "@/lib/instrument";
import type { Instrument, TradeDirection, TradeStatus, TradeView } from "@/lib/types";

const PAGE_SIZE = 25;
const ALL_FILTERS = "ALL";
const DIRECTION_OPTIONS: TradeDirection[] = ["BUY", "SELL"];
const STATUS_OPTIONS: TradeStatus[] = ["PENDING_PRICE", "PENDING_FX", "SETTLED", "CANCELLED"];

const { t } = useI18n();
const route = useRoute();
const router = useRouter();

const trades = ref<TradeView[]>([]);
const instrumentMap = ref<Record<string, Instrument>>({});
const loading = shallowRef(false);
const error = shallowRef("");
const total = shallowRef(0);
const totalPages = shallowRef(0);
const directionFilter = ref<TradeDirection | typeof ALL_FILTERS>(ALL_FILTERS);
const statusFilter = ref<TradeStatus | typeof ALL_FILTERS>(ALL_FILTERS);
const startTimeFilter = ref("");
const endTimeFilter = ref("");

let loadToken = 0;

const instrumentId = computed(() => firstQueryValue(route.query.instrumentId));
const direction = computed(() => parseDirection(firstQueryValue(route.query.direction)));
const status = computed(() => parseStatus(firstQueryValue(route.query.status)));
const startTime = computed(() => firstQueryValue(route.query.startTime));
const endTime = computed(() => firstQueryValue(route.query.endTime));
const page = computed(() => normalizePage(firstQueryValue(route.query.page)));
const showInstrument = computed(() => !instrumentId.value);
const emptyText = computed(() => (instrumentId.value ? t("tradeHistory.emptyForInstrument") : t("tradeHistory.empty")));
const splitInstrument = computed(() => (instrumentId.value ? splitInstrumentId(instrumentId.value) : null));
const pageStart = computed(() => (total.value === 0 ? 0 : page.value * PAGE_SIZE + 1));
const pageEnd = computed(() => Math.min((page.value + 1) * PAGE_SIZE, total.value));

function firstQueryValue(value: unknown): string | undefined {
    if (Array.isArray(value)) {
        return typeof value[0] === "string" ? value[0] : undefined;
    }
    return typeof value === "string" ? value : undefined;
}

function normalizePage(value: string | undefined): number {
    if (!value) {
        return 0;
    }
    const parsed = Number(value);
    if (!Number.isInteger(parsed) || parsed < 0) {
        return 0;
    }
    return parsed;
}

function parseDirection(value: string | undefined): TradeDirection | undefined {
    return DIRECTION_OPTIONS.find((option) => option === value);
}

function parseStatus(value: string | undefined): TradeStatus | undefined {
    return STATUS_OPTIONS.find((option) => option === value);
}

function directionText(direction: TradeDirection): string {
    return t(direction === "BUY" ? "trade.buy" : "trade.sell");
}

function statusText(status: TradeStatus): string {
    return t(`trade.status.${status}`);
}

function syncFiltersFromRoute() {
    directionFilter.value = direction.value ?? ALL_FILTERS;
    statusFilter.value = status.value ?? ALL_FILTERS;
    startTimeFilter.value = startTime.value ?? "";
    endTimeFilter.value = endTime.value ?? "";
}

function currentQuery(nextPage = 0): Record<string, string> {
    const query: Record<string, string> = {};
    if (instrumentId.value) {
        query.instrumentId = instrumentId.value;
    }
    if (directionFilter.value !== ALL_FILTERS) {
        query.direction = directionFilter.value;
    }
    if (statusFilter.value !== ALL_FILTERS) {
        query.status = statusFilter.value;
    }
    if (startTimeFilter.value) {
        query.startTime = startTimeFilter.value;
    }
    if (endTimeFilter.value) {
        query.endTime = endTimeFilter.value;
    }
    if (nextPage > 0) {
        query.page = String(nextPage);
    }
    return query;
}

function applyFilters() {
    router.push({ name: "portfolio-trades", query: currentQuery() });
}

function clearFilters() {
    directionFilter.value = ALL_FILTERS;
    statusFilter.value = ALL_FILTERS;
    startTimeFilter.value = "";
    endTimeFilter.value = "";
    router.push({ name: "portfolio-trades", query: currentQuery() });
}

async function load() {
    const token = ++loadToken;
    loading.value = true;
    error.value = "";
    try {
        const result = await portfolioApi.trades({
            instrumentId: instrumentId.value,
            direction: direction.value,
            status: status.value,
            startTime: startTime.value,
            endTime: endTime.value,
            page: page.value,
            size: PAGE_SIZE,
        });
        if (token !== loadToken) {
            return;
        }
        trades.value = result.content;
        total.value = result.total;
        totalPages.value = result.totalPages ?? Math.ceil(result.total / result.size);
        const instruments = await loadInstruments(result.content);
        if (token !== loadToken) {
            return;
        }
        instrumentMap.value = instruments;
    } catch (e) {
        if (token !== loadToken) {
            return;
        }
        trades.value = [];
        instrumentMap.value = {};
        total.value = 0;
        totalPages.value = 0;
        error.value = e instanceof Error ? e.message : t("tradeHistory.loadFailed");
    } finally {
        if (token === loadToken) {
            loading.value = false;
        }
    }
}

async function loadInstruments(trades: TradeView[]): Promise<Record<string, Instrument>> {
    const instrumentIds = Array.from(new Set(trades.map((trade) => trade.instrumentId)));
    const instruments = await marketApi.instruments(instrumentIds).catch(() => []);
    return Object.fromEntries(instruments.map((instrument) => [instrument.id, instrument]));
}

function goBack() {
    if (instrumentId.value) {
        router.push({ name: "instrument", params: { instrumentId: instrumentId.value } });
        return;
    }
    router.push({ name: "portfolio" });
}

function goPage(nextPage: number) {
    router.push({ name: "portfolio-trades", query: currentQuery(nextPage) });
}

watch(() => [direction.value, status.value, startTime.value, endTime.value] as const, syncFiltersFromRoute, {
    immediate: true,
});
watch(
    () => [instrumentId.value, direction.value, status.value, startTime.value, endTime.value, page.value] as const,
    load,
    { immediate: true },
);
</script>

<template>
  <div class="h-full overflow-y-auto bg-background text-foreground">
    <main class="px-4 py-5 pb-32 sm:px-6 sm:py-6 sm:pb-24 lg:px-12">
      <div class="mx-auto max-w-5xl">
        <div class="mb-5 flex items-start justify-between gap-4">
          <div class="min-w-0">
            <button
              type="button"
              class="mb-3 inline-flex items-center gap-2 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground"
              @click="goBack"
            >
              <ArrowLeft class="size-4" />
              <span>{{ instrumentId ? t("instrument.back") : t("tradeHistory.backToPortfolio") }}</span>
            </button>
            <h1 class="text-2xl font-semibold tracking-tight text-foreground">
              {{ t("tradeHistory.title") }}
            </h1>
            <div v-if="splitInstrument" class="mt-2 flex items-center gap-2">
              <span class="text-base font-medium text-foreground">{{ splitInstrument.code }}</span>
              <Badge v-if="splitInstrument.type" variant="secondary" class="text-[10px]">
                {{ t(instrumentTypeKey(splitInstrument.type)) }}
              </Badge>
            </div>
          </div>
          <div class="shrink-0 text-right text-sm tabular-nums text-muted-foreground">
            <div>{{ t("tradeHistory.totalCount", { count: total }) }}</div>
            <div v-if="total > 0">{{ pageStart }}-{{ pageEnd }}</div>
          </div>
        </div>

        <div class="mb-4 grid gap-3 border-y border-border/60 py-3 md:grid-cols-2 lg:grid-cols-5">
          <Select v-model="directionFilter">
            <SelectTrigger class="h-9">
              <SelectValue :placeholder="t('tradeHistory.allDirections')" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem :value="ALL_FILTERS">{{ t("tradeHistory.allDirections") }}</SelectItem>
              <SelectItem v-for="option in DIRECTION_OPTIONS" :key="option" :value="option">
                {{ directionText(option) }}
              </SelectItem>
            </SelectContent>
          </Select>
          <Select v-model="statusFilter">
            <SelectTrigger class="h-9">
              <SelectValue :placeholder="t('tradeHistory.allStatuses')" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem :value="ALL_FILTERS">{{ t("tradeHistory.allStatuses") }}</SelectItem>
              <SelectItem v-for="option in STATUS_OPTIONS" :key="option" :value="option">
                {{ statusText(option) }}
              </SelectItem>
            </SelectContent>
          </Select>
          <DateTimePicker v-model="startTimeFilter" :placeholder="t('tradeHistory.startTime')" />
          <DateTimePicker v-model="endTimeFilter" :placeholder="t('tradeHistory.endTime')" />
          <div class="flex gap-2 lg:justify-end">
            <Button class="flex-1 lg:flex-none" size="sm" :disabled="loading" @click="applyFilters">
              {{ t("common.apply") }}
            </Button>
            <Button class="flex-1 lg:flex-none" size="sm" variant="outline" :disabled="loading" @click="clearFilters">
              {{ t("tradeHistory.clearFilters") }}
            </Button>
          </div>
        </div>

        <p
          v-if="error"
          class="mb-4 rounded-lg border border-destructive/30 bg-destructive/5 px-3 py-2 text-sm text-destructive"
        >
          {{ error }}
        </p>

        <div v-if="loading" class="flex items-center justify-center rounded-lg border border-border/60 py-16">
          <Loader2 class="size-5 animate-spin text-muted-foreground" />
        </div>

        <TradeHistoryList
          v-else
          :trades="trades"
          :empty-text="emptyText"
          :show-instrument="showInstrument"
          :instrument-map="instrumentMap"
        />

        <div v-if="total > PAGE_SIZE" class="mt-3 flex items-center justify-between">
          <span class="text-xs tabular-nums text-muted-foreground">
            {{ t("tradeHistory.pageRange", { start: pageStart, end: pageEnd, total }) }}
          </span>
          <div class="flex gap-1">
            <Button size="icon-sm" variant="outline" :disabled="page <= 0 || loading" @click="goPage(page - 1)">
              <ChevronLeft class="size-3.5" />
            </Button>
            <Button
              size="icon-sm"
              variant="outline"
              :disabled="page >= totalPages - 1 || loading"
              @click="goPage(page + 1)"
            >
              <ChevronRight class="size-3.5" />
            </Button>
          </div>
        </div>
      </div>
    </main>
  </div>
</template>
