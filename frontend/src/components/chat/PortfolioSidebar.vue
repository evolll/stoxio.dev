<script setup lang="ts">
import { computed, onActivated, onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import { RouterLink } from "vue-router";
import { marketApi, portfolioApi } from "@/lib/services";
import type { PortfolioSummary, Position, Quote, WatchlistItem } from "@/lib/types";
import { formatMoney, formatPercent, formatSignedMoney, trendClass } from "@/lib/format";
import { pricedMoney, pricedNumber } from "@/lib/position-pricing";
import { usePrefsStore } from "@/stores/prefs";
import StockListItem from "@/components/StockListItem.vue";
import IndexBoard from "@/components/IndexBoard.vue";
import { ArrowRight, Newspaper } from "lucide-vue-next";

const { t } = useI18n();
const prefs = usePrefsStore();
const props = withDefaults(
    defineProps<{
        embedded?: boolean;
    }>(),
    {
        embedded: false,
    },
);
const summary = ref<PortfolioSummary | null>(null);
const positions = ref<Position[]>([]);
const watchlistItems = ref<WatchlistItem[]>([]);
const watchlistQuotes = ref<Map<string, Quote>>(new Map());
const contextLoading = ref(true);
const sidebarClasses = computed(() =>
    props.embedded ? "w-full" : "hidden w-[22rem] shrink-0 overflow-y-auto border-l border-border/50 lg:block",
);

async function loadContext() {
    contextLoading.value = true;
    try {
        const [s, p, w] = await Promise.allSettled([
            portfolioApi.summary(),
            portfolioApi.positions(),
            portfolioApi.watchlist(),
        ]);
        if (s.status === "fulfilled") {
            summary.value = s.value;
        }
        if (p.status === "fulfilled") {
            positions.value = p.value ?? [];
        }
        if (w.status === "fulfilled") {
            watchlistItems.value = w.value ?? [];
        }

        const allSymbols = [
            ...positions.value.slice(0, 6).map((p) => p.instrumentId),
            ...watchlistItems.value.slice(0, 4).map((w) => w.instrumentId),
        ];
        const uniqueSymbols = [...new Set(allSymbols)];

        const quotes = uniqueSymbols.length
            ? await marketApi.quotes(uniqueSymbols, prefs.displayCurrency).catch(() => [])
            : [];
        const qMap = new Map<string, Quote>();
        quotes.forEach((quote) => {
            qMap.set(quote.instrumentId, quote);
        });
        watchlistQuotes.value = qMap;
    } catch {
        // Non-fatal
    } finally {
        contextLoading.value = false;
    }
}

onMounted(loadContext);
onActivated(loadContext);
</script>

<template>
  <div :class="sidebarClasses">
    <div class="p-4">
      <!-- Portfolio summary -->
      <div class="pb-3">
        <div class="flex items-center justify-between">
          <span class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">
            {{ t("dashboard.totalValue") }}
          </span>
          <RouterLink
            :to="{ name: 'portfolio' }"
            class="flex items-center gap-1 text-xs font-medium text-primary hover:underline"
          >
            {{ t("common.viewDetails") }}
            <ArrowRight class="size-3" />
          </RouterLink>
        </div>
        <div class="mt-1 text-hero text-3xl text-foreground">
          {{ formatMoney(summary?.totalValue) }}
        </div>
        <div class="mt-0.5 flex items-baseline gap-2">
          <span class="text-sm font-semibold tabular-nums" :class="trendClass(summary?.total?.profitLoss)">
            {{ formatSignedMoney(summary?.total?.profitLoss) }}
          </span>
          <span
            v-if="summary?.total?.percent != null"
            class="text-sm font-medium tabular-nums"
            :class="trendClass(summary.total?.percent)"
          >
            {{ formatPercent(summary.total?.percent) }}
          </span>
        </div>
      </div>

      <div class="mt-3 pt-3">
        <!-- Market indices -->
        <IndexBoard class="mb-4" />

        <!-- Positions -->
        <div class="mb-4">
          <div class="mb-1 flex items-center justify-between">
            <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
              {{ t("dashboard.positions") }}
            </span>
            <span class="text-[11px] tabular-nums text-muted-foreground">{{ positions.length }}</span>
          </div>
          <div v-if="contextLoading" class="space-y-1">
            <div v-for="i in 3" :key="i" class="skeleton h-11 rounded-lg" />
          </div>
          <div v-else-if="positions.length">
            <StockListItem
              v-for="pos in positions.slice(0, 8)"
              :key="pos.instrumentId"
              :instrument-id="pos.instrumentId"
              :name="pos.name"
              :price="pricedMoney(pos, pos.lastPrice)"
              :change-percent="pricedNumber(pos, pos.today.percent)"
              :quantity="pos.quantity"
              :market-value="pricedMoney(pos, pos.marketValue)"
              :profit-loss="pricedMoney(pos, pos.total.profitLoss)"
              :profit-loss-percent="pricedNumber(pos, pos.total.percent)"
              compact
              :to="{ name: 'instrument', params: { instrumentId: pos.instrumentId } }"
            />
          </div>
          <p v-else class="py-3 text-center text-xs text-muted-foreground">
            {{ t("dashboard.noPositions") }}
          </p>
        </div>

        <!-- Watchlist -->
        <div class="mb-4">
          <div class="mb-1 flex items-center justify-between">
            <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
              {{ t("dashboard.watchlist") }}
            </span>
            <span class="text-[11px] tabular-nums text-muted-foreground">{{ watchlistItems.length }}</span>
          </div>
          <div v-if="!contextLoading && watchlistItems.length">
            <StockListItem
              v-for="item in watchlistItems.slice(0, 6)"
              :key="item.instrumentId"
              :instrument-id="item.instrumentId"
              :name="item.name ?? undefined"
              :price="watchlistQuotes.get(item.instrumentId)?.last"
              :change-percent="watchlistQuotes.get(item.instrumentId)?.changePercent"
              compact
              :to="{ name: 'instrument', params: { instrumentId: item.instrumentId } }"
            />
          </div>
          <p v-else-if="!contextLoading" class="py-3 text-center text-xs text-muted-foreground">
            {{ t("dashboard.emptyWatchlist") }}
          </p>
        </div>

        <!-- News link -->
        <RouterLink
          :to="{ name: 'news' }"
          class="hover-surface flex w-full items-center justify-center gap-2 rounded-md py-2 text-sm font-medium text-muted-foreground transition-colors hover:text-primary"
        >
          <Newspaper class="size-3.5" />
          {{ t("nav.news") }}
        </RouterLink>
      </div>
    </div>
  </div>
</template>
