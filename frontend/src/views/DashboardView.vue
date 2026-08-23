<script setup lang="ts">
// Dashboard: portfolio summary, macro strip, positions/watchlist, news feed.
import { onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import { MessageSquare, RefreshCw, Search, TrendingUp } from "lucide-vue-next";
import { macroApi, marketApi, newsApi, portfolioApi } from "@/lib/services";
import type { MacroDataPoint, NewsItem, PortfolioSummary, Position, Quote, WatchlistItem } from "@/lib/types";
import { formatMacroValue } from "@/lib/macro";
import { formatMoney, formatNumber, formatPercent, formatSignedMoney, trendClass } from "@/lib/format";
import { pricedMoney, pricedNumber } from "@/lib/position-pricing";
import { usePrefsStore } from "@/stores/prefs";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Badge } from "@/components/ui/badge";

import { instrumentTypeKey, splitInstrumentId } from "@/lib/instrument";

const router = useRouter();
const { t } = useI18n();
const prefs = usePrefsStore();

const summary = ref<PortfolioSummary | null>(null);
const positions = ref<Position[]>([]);
const watchlistItems = ref<WatchlistItem[]>([]);
const watchlistQuotes = ref<Map<string, Quote>>(new Map());
const macroPoints = ref<MacroDataPoint[]>([]);
const newsItems = ref<NewsItem[]>([]);
const loading = ref(false);
const error = ref("");

async function load() {
    loading.value = true;
    error.value = "";
    try {
        const [s, p, w, macro, news] = await Promise.allSettled([
            portfolioApi.summary(),
            portfolioApi.positions(),
            portfolioApi.watchlist(),
            macroApi.latest("CN").catch(() => []),
            newsApi
                .byCategory("general", 0, 6)
                .then((page) => page.content)
                .catch(() => []),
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
        if (macro.status === "fulfilled") {
            macroPoints.value = macro.value ?? [];
        }
        if (news.status === "fulfilled") {
            newsItems.value = news.value ?? [];
        }
        if (p.status === "rejected" || (s.status === "rejected" && w.status === "rejected")) {
            error.value = t("dashboard.loadFailed");
        }
        const map = new Map<string, Quote>();
        const instrumentIds = watchlistItems.value.map((item) => item.instrumentId);
        const quotes = instrumentIds.length
            ? await marketApi.quotes(instrumentIds, prefs.displayCurrency).catch(() => [])
            : [];
        quotes.forEach((quote) => {
            map.set(quote.instrumentId, quote);
        });
        watchlistQuotes.value = map;
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("dashboard.loadFailed");
    } finally {
        loading.value = false;
    }
}

function openSymbol(instrumentId: string) {
    router.push({ name: "instrument", params: { instrumentId } });
}

// Re-fetch when the display currency changes so prices/values reflect the new currency immediately.
watch(() => prefs.displayCurrency, load);
onMounted(load);
</script>

<template>
  <div class="space-y-6">
    <!-- Header -->
    <div class="flex items-center justify-between">
      <h1 class="text-2xl font-semibold tracking-tight">{{ t("dashboard.title") }}</h1>
      <div class="flex items-center gap-2">
        <Button variant="ghost" size="sm" @click="router.push({ name: 'market' })">
          <Search class="size-4" />
          {{ t("dashboard.searchShortcut") }}
        </Button>
        <Button variant="ghost" size="sm" @click="router.push({ name: 'chat' })">
          <MessageSquare class="size-4" />
          {{ t("dashboard.chatShortcut") }}
        </Button>
        <Button variant="outline" size="sm" :disabled="loading" @click="load">
          <RefreshCw class="size-4" :class="{ 'animate-spin': loading }" />
          {{ t("dashboard.refresh") }}
        </Button>
      </div>
    </div>

    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <!-- Summary -->
    <div class="grid gap-4 sm:grid-cols-3">
      <Card>
        <CardContent class="flex items-center justify-between py-4">
          <div>
            <div class="text-sm text-muted-foreground">{{ t("dashboard.totalValue") }}</div>
            <div class="mt-1 text-2xl font-semibold tabular-nums">
              {{ formatMoney(summary?.totalValue) }}
            </div>
          </div>
          <TrendingUp class="size-6 text-muted-foreground" />
        </CardContent>
      </Card>
      <Card>
        <CardContent class="py-4">
          <div class="text-sm text-muted-foreground">{{ t("dashboard.totalPnl") }}</div>
          <div class="mt-1 text-2xl font-semibold tabular-nums" :class="trendClass(summary?.total?.profitLoss)">
            {{ formatSignedMoney(summary?.total?.profitLoss) }}
          </div>
        </CardContent>
      </Card>
      <Card>
        <CardContent class="py-4">
          <div class="text-sm text-muted-foreground">{{ t("dashboard.positionCount") }}</div>
          <div class="mt-1 text-2xl font-semibold tabular-nums">{{ positions.length }}</div>
        </CardContent>
      </Card>
    </div>

    <!-- Macro strip -->
    <div v-if="macroPoints.length" class="space-y-2">
      <div>
        <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
          {{ t("dashboard.macroIndicators") }}
        </span>
      </div>
      <div class="flex gap-3 overflow-x-auto pb-1">
        <div
          v-for="mp in macroPoints"
          :key="mp.indicator"
          class="flex shrink-0 items-center gap-3 rounded-lg border px-4 py-2.5"
        >
          <div>
            <div class="text-xs text-muted-foreground">{{ t(`macro.indicators.${mp.indicator}`) }}</div>
            <div class="text-base font-semibold tabular-nums">{{ formatMacroValue(mp) }}</div>
          </div>
          <div class="text-xs text-muted-foreground">{{ mp.date }}</div>
        </div>
      </div>
    </div>

    <!-- Main content: 2-column -->
    <div class="grid gap-6 lg:grid-cols-3">
      <!-- Left: positions & watchlist -->
      <div class="space-y-6 lg:col-span-2">
        <Tabs default-value="positions">
          <TabsList>
            <TabsTrigger value="positions">{{ t("dashboard.positions") }}</TabsTrigger>
            <TabsTrigger value="watchlist">{{ t("dashboard.watchlist") }}</TabsTrigger>
          </TabsList>

          <!-- Positions -->
          <TabsContent value="positions">
            <Card>
              <CardContent class="px-0">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>{{ t("dashboard.table.symbol") }}</TableHead>
                      <TableHead class="text-right">{{ t("dashboard.table.qty") }}</TableHead>
                      <TableHead class="text-right">{{ t("dashboard.table.cost") }}</TableHead>
                      <TableHead class="text-right">{{ t("dashboard.table.last") }}</TableHead>
                      <TableHead class="text-right">{{ t("dashboard.table.marketValue") }}</TableHead>
                      <TableHead class="text-right">{{ t("dashboard.table.pnl") }}</TableHead>
                      <TableHead class="text-right">{{ t("dashboard.table.pnlPercent") }}</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    <TableRow
                      v-for="pos in positions"
                      :key="pos.instrumentId"
                      class="cursor-pointer"
                      @click="openSymbol(pos.instrumentId)"
                    >
                      <TableCell>
                        <div class="flex items-center gap-1.5">
                          <span class="font-medium">{{ splitInstrumentId(pos.instrumentId).code }}</span>
                          <Badge
                            v-if="splitInstrumentId(pos.instrumentId).type"
                            variant="secondary"
                            class="text-[10px]"
                          >
                            {{ t(instrumentTypeKey(splitInstrumentId(pos.instrumentId).type)) }}
                          </Badge>
                        </div>
                        <div class="text-sm text-muted-foreground">{{ pos.name }}</div>
                      </TableCell>
                      <TableCell class="text-right tabular-nums">{{ formatNumber(pos.quantity, 0) }}</TableCell>
                      <TableCell class="text-right tabular-nums">{{ formatMoney(pos.costPrice) }}</TableCell>
                      <TableCell class="text-right tabular-nums">{{
                        formatMoney(pricedMoney(pos, pos.lastPrice))
                      }}</TableCell>
                      <TableCell class="text-right tabular-nums">{{
                        formatMoney(pricedMoney(pos, pos.marketValue))
                      }}</TableCell>
                      <TableCell
                        class="text-right tabular-nums"
                        :class="trendClass(pricedMoney(pos, pos.total.profitLoss))"
                      >
                        {{ formatSignedMoney(pricedMoney(pos, pos.total.profitLoss)) }}
                      </TableCell>
                      <TableCell
                        class="text-right tabular-nums"
                        :class="trendClass(pricedNumber(pos, pos.total.percent))"
                      >
                        {{ formatPercent(pricedNumber(pos, pos.total.percent)) }}
                      </TableCell>
                    </TableRow>
                    <TableRow v-if="!positions.length">
                      <TableCell colspan="7" class="py-8 text-center text-muted-foreground">
                        {{ t("dashboard.noPositions") }}
                      </TableCell>
                    </TableRow>
                  </TableBody>
                </Table>
              </CardContent>
            </Card>
          </TabsContent>

          <!-- Watchlist -->
          <TabsContent value="watchlist">
            <Card>
              <CardContent class="px-0">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>{{ t("dashboard.table.symbol") }}</TableHead>
                      <TableHead>{{ t("dashboard.table.name") }}</TableHead>
                      <TableHead class="text-right">{{ t("dashboard.table.last") }}</TableHead>
                      <TableHead class="text-right">{{ t("dashboard.table.change") }}</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    <TableRow
                      v-for="item in watchlistItems"
                      :key="item.instrumentId"
                      class="cursor-pointer"
                      @click="openSymbol(item.instrumentId)"
                    >
                      <TableCell>
                        <div class="flex items-center gap-1.5">
                          <span class="font-medium">{{ splitInstrumentId(item.instrumentId).code }}</span>
                          <Badge
                            v-if="splitInstrumentId(item.instrumentId).type"
                            variant="secondary"
                            class="text-[10px]"
                          >
                            {{ t(instrumentTypeKey(splitInstrumentId(item.instrumentId).type)) }}
                          </Badge>
                        </div>
                      </TableCell>
                      <TableCell class="text-muted-foreground">
                        {{ item.name ?? "—" }}
                      </TableCell>
                      <TableCell class="text-right tabular-nums">
                        {{ formatMoney(watchlistQuotes.get(item.instrumentId)?.last) }}
                      </TableCell>
                      <TableCell
                        class="text-right tabular-nums"
                        :class="trendClass(watchlistQuotes.get(item.instrumentId)?.changePercent)"
                      >
                        {{ formatPercent(watchlistQuotes.get(item.instrumentId)?.changePercent) }}
                      </TableCell>
                    </TableRow>
                    <TableRow v-if="!watchlistItems.length">
                      <TableCell colspan="4" class="py-8 text-center text-muted-foreground">
                        {{ t("dashboard.emptyWatchlist") }}
                      </TableCell>
                    </TableRow>
                  </TableBody>
                </Table>
              </CardContent>
            </Card>
          </TabsContent>
        </Tabs>
      </div>

      <!-- Right: news feed -->
      <div>
        <Card>
          <CardHeader class="pb-2">
            <CardTitle class="text-base">{{ t("dashboard.latestNews") }}</CardTitle>
          </CardHeader>
          <CardContent class="space-y-2">
            <a
              v-for="(n, i) in newsItems"
              :key="i"
              :href="n.url || '#'"
              target="_blank"
              rel="noopener"
              class="row-hover block rounded-md px-2 py-2"
            >
              <div class="line-clamp-2 text-base font-medium">{{ n.title }}</div>
              <div class="mt-0.5 text-xs text-muted-foreground">{{ n.source }}</div>
            </a>
            <p v-if="!newsItems.length" class="py-6 text-center text-sm text-muted-foreground">
              {{ t("dashboard.noNews") }}
            </p>
          </CardContent>
        </Card>
      </div>
    </div>
  </div>
</template>
