<script setup lang="ts">
// Search instruments, show quotes, and a small movers list.
import { onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import { Loader2, Plus, Search } from "lucide-vue-next";
import { marketApi, portfolioApi } from "@/lib/services";
import type { Instrument, Money, Quote, WatchlistItem } from "@/lib/types";
import { formatMoney, formatPercent, trendClass } from "@/lib/format";
import { usePrefsStore } from "@/stores/prefs";
import { useInfiniteScroll } from "@/lib/useInfiniteScroll";
import { instrumentRegionKey, instrumentTypeKey } from "@/lib/instrument";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

const router = useRouter();
const { t } = useI18n();
const prefs = usePrefsStore();

const ALL_FILTERS = "ALL";
const TYPE_OPTIONS = ["STOCK", "FUND", "ETF", "INDEX", "BOND", "FUTURES", "CURRENCY", "CRYPTO"] as const;
const REGION_OPTIONS = ["CN", "US", "HK", "GLOBAL"] as const;

const keyword = ref("");
const typeFilter = ref(ALL_FILTERS);
const regionFilter = ref(ALL_FILTERS);
const results = ref<Instrument[]>([]);
const searching = ref(false);
const error = ref("");
const hasMore = ref(false);
const sentinel = ref<HTMLElement | null>(null);
const PAGE_SIZE = 30;
let offset = 0;

const movers = ref<Array<{ instrumentId: string; name: string | null; last: Money; changePercent: number }>>([]);

let debounce: ReturnType<typeof setTimeout> | undefined;

async function fetchPage() {
    const kw = keyword.value.trim();
    if (!kw) {
        return;
    }
    searching.value = true;
    error.value = "";
    try {
        const page =
            (await marketApi.search(kw, {
                offset,
                limit: PAGE_SIZE,
                ...(typeFilter.value !== ALL_FILTERS ? { type: typeFilter.value } : {}),
                ...(regionFilter.value !== ALL_FILTERS ? { region: regionFilter.value } : {}),
            })) ?? [];
        results.value = offset === 0 ? page : [...results.value, ...page];
        offset += page.length;
        hasMore.value = page.length === PAGE_SIZE;
    } catch (e) {
        error.value = e instanceof Error ? e.message : t("market.searchFailed");
        hasMore.value = false;
    } finally {
        searching.value = false;
    }
}

function resetAndSearch() {
    const kw = keyword.value.trim();
    results.value = [];
    offset = 0;
    hasMore.value = false;
    if (kw) {
        fetchPage();
    }
}

watch([keyword, typeFilter, regionFilter], () => {
    if (debounce) {
        clearTimeout(debounce);
    }
    debounce = setTimeout(resetAndSearch, 300);
});

useInfiniteScroll({
    sentinel,
    hasMore,
    onLoadMore: fetchPage,
});

async function loadMovers() {
    // Movers are derived from the watchlist quotes as a lightweight stand-in. The display name comes
    // from the watchlist item (quotes no longer carry a name).
    try {
        const items: WatchlistItem[] = (await portfolioApi.watchlist()) ?? [];
        const instrumentIds = items.map((item) => item.instrumentId);
        const quotes = await marketApi.quotes(instrumentIds, prefs.displayCurrency).catch(() => []);
        const quoteMap = new Map(quotes.map((quote) => [quote.instrumentId, quote]));
        movers.value = items
            .map((item) => ({ item, quote: quoteMap.get(item.instrumentId) ?? null }))
            .filter((entry): entry is { item: WatchlistItem; quote: Quote } => entry.quote !== null)
            .map(({ item, quote }) => ({
                instrumentId: item.instrumentId,
                name: item.name,
                last: quote.last,
                changePercent: quote.changePercent,
            }))
            .sort((a, b) => Math.abs(b.changePercent) - Math.abs(a.changePercent));
    } catch {
        movers.value = [];
    }
}

function open(instrumentId: string) {
    router.push({ name: "instrument", params: { instrumentId } });
}

async function addWatch(instrumentId: string) {
    try {
        await portfolioApi.addWatch(instrumentId);
        await loadMovers();
    } catch {
        // Non-fatal in this view.
    }
}

// Re-fetch movers when the display currency changes so prices reflect the new currency immediately.
watch(() => prefs.displayCurrency, loadMovers);
onMounted(loadMovers);
</script>

<template>
  <div class="space-y-6">
    <h1 class="text-2xl font-semibold tracking-tight">{{ t("market.title") }}</h1>

    <form
      class="grid gap-3 border-y border-border/60 py-3 md:grid-cols-[minmax(0,1fr)_10rem_10rem_auto]"
      @submit.prevent="resetAndSearch"
    >
      <div class="relative flex-1">
        <Search class="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input v-model="keyword" class="pl-9" :placeholder="t('market.searchPlaceholder')" />
        <Loader2
          v-if="searching"
          class="absolute right-3 top-1/2 size-4 -translate-y-1/2 animate-spin text-muted-foreground"
        />
      </div>
      <Select v-model="typeFilter">
        <SelectTrigger class="h-10">
          <SelectValue :placeholder="t('market.filters.allTypes')" />
        </SelectTrigger>
        <SelectContent>
          <SelectItem :value="ALL_FILTERS">{{ t("market.filters.allTypes") }}</SelectItem>
          <SelectItem v-for="option in TYPE_OPTIONS" :key="option" :value="option">
            {{ t(instrumentTypeKey(option)) }}
          </SelectItem>
        </SelectContent>
      </Select>
      <Select v-model="regionFilter">
        <SelectTrigger class="h-10">
          <SelectValue :placeholder="t('market.filters.allRegions')" />
        </SelectTrigger>
        <SelectContent>
          <SelectItem :value="ALL_FILTERS">{{ t("market.filters.allRegions") }}</SelectItem>
          <SelectItem v-for="option in REGION_OPTIONS" :key="option" :value="option">
            {{ t(instrumentRegionKey(option)) }}
          </SelectItem>
        </SelectContent>
      </Select>
      <Button type="submit" class="md:w-auto" :disabled="searching || !keyword.trim()">
        <Search v-if="!searching" class="size-4" />
        {{ t("common.search") }}
      </Button>
    </form>

    <p v-if="error" class="text-sm text-destructive">{{ error }}</p>

    <div class="grid gap-6 lg:grid-cols-3">
      <!-- Results -->
      <section class="overflow-hidden rounded-lg border border-border/60 lg:col-span-2">
        <div class="border-b border-border/60 px-3 py-2">
          <h2 class="text-base font-semibold text-foreground">{{ t("market.results") }}</h2>
        </div>
        <div class="px-0">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{{ t("market.table.symbol") }}</TableHead>
                <TableHead>{{ t("market.table.name") }}</TableHead>
                <TableHead>{{ t("market.table.type") }}</TableHead>
                <TableHead>{{ t("market.table.region") }}</TableHead>
                <TableHead class="text-right">{{ t("market.table.action") }}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              <TableRow v-for="r in results" :key="r.id" class="cursor-pointer" @click="open(r.id)">
                <TableCell class="font-medium">{{ r.code }}</TableCell>
                <TableCell class="text-muted-foreground">{{ r.name }}</TableCell>
                <TableCell
                  ><Badge variant="secondary">{{ t(instrumentTypeKey(r.type)) }}</Badge></TableCell
                >
                <TableCell
                  ><Badge variant="outline">{{ t(instrumentRegionKey(r.region)) }}</Badge></TableCell
                >
                <TableCell class="text-right">
                  <Tooltip>
                    <TooltipTrigger as-child>
                      <Button
                        variant="ghost"
                        size="icon-sm"
                        :aria-label="t('instrument.addToWatchlist')"
                        @click.stop="addWatch(r.id)"
                      >
                        <Plus class="size-4" />
                      </Button>
                    </TooltipTrigger>
                    <TooltipContent>{{ t("instrument.addToWatchlist") }}</TooltipContent>
                  </Tooltip>
                </TableCell>
              </TableRow>
              <TableRow v-if="!results.length && !searching">
                <TableCell colspan="5" class="py-8 text-center text-muted-foreground">
                  {{ keyword ? t("market.noMatches") : t("market.startTyping") }}
                </TableCell>
              </TableRow>
              <!-- Infinite-scroll sentinel row: loads the next page when it scrolls into view. -->
              <TableRow v-if="hasMore">
                <TableCell colspan="5" class="py-3 text-center">
                  <div ref="sentinel" class="flex justify-center">
                    <Loader2 v-if="searching" class="size-4 animate-spin text-muted-foreground" />
                  </div>
                </TableCell>
              </TableRow>
            </TableBody>
          </Table>
        </div>
      </section>

      <!-- Movers -->
      <aside class="rounded-lg border border-border/60">
        <div class="border-b border-border/60 px-3 py-2">
          <h2 class="text-base font-semibold text-foreground">{{ t("market.movers") }}</h2>
        </div>
        <div class="space-y-1 p-2">
          <button
            v-for="m in movers"
            :key="m.instrumentId"
            class="row-hover flex w-full items-center justify-between rounded-md px-2 py-2 text-left"
            @click="open(m.instrumentId)"
          >
            <div>
              <div class="font-medium">{{ m.instrumentId }}</div>
              <div class="text-sm text-muted-foreground">{{ m.name }}</div>
            </div>
            <div class="text-right">
              <div class="tabular-nums">{{ formatMoney(m.last) }}</div>
              <div class="text-sm tabular-nums" :class="trendClass(m.changePercent)">
                {{ formatPercent(m.changePercent) }}
              </div>
            </div>
          </button>
          <p v-if="!movers.length" class="py-6 text-center text-sm text-muted-foreground">
            {{ t("market.noMovers") }}
          </p>
        </div>
      </aside>
    </div>
  </div>
</template>
