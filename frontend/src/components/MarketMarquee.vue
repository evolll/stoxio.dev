<script setup lang="ts">
// Navbar info ticker — a single-line VERTICAL FLIP carousel that lives inside
// the top navbar. One item is shown at a time inside a one-row window; after a
// few seconds it flips up to the next item (slide + fade), looping back to the
// first. Rotates through:
//  - The user's total portfolio value (portfolio summary)
//  - A few headline index quotes (change %)
//  - The latest news headlines
// All data is fetched best-effort; any failing source is silently skipped.
// Flipping pauses on hover. Respects prefers-reduced-motion (static display).
import { onBeforeUnmount, onMounted, ref, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { RouterLink } from "vue-router";
import type { RouteLocationRaw } from "vue-router";
import { Newspaper, TrendingDown, TrendingUp, Wallet } from "lucide-vue-next";
import { marketApi, newsApi, portfolioApi } from "@/lib/services";
import { formatMoney, formatPercent } from "@/lib/format";
import { instrumentNameOrCode } from "@/lib/instrument";
import { CORE_INDEX_INSTRUMENT_IDS } from "@/lib/market-indices";
import { usePrefsStore } from "@/stores/prefs";

const { t } = useI18n();
const prefs = usePrefsStore();
const props = withDefaults(
    defineProps<{
        includePortfolio?: boolean;
    }>(),
    {
        includePortfolio: true,
    },
);

// Headline indices to surface. These are canonical ids in `TYPE.code` form,
// which the backend resolves directly (a bare "000001" would be ambiguous).
const INDEX_IDS = CORE_INDEX_INSTRUMENT_IDS.slice(0, 5);

interface Item {
    kind: "portfolio" | "index" | "news";
    instrumentId?: string;
    label: string;
    percent?: number | null;
    newsId?: string;
}

const items = ref<Item[]>([]);
const currentIndex = shallowRef(0);

// How long each item stays visible before flipping to the next one.
const FLIP_INTERVAL_MS = 3500;
let timer: ReturnType<typeof setInterval> | null = null;

function startTimer() {
    stopTimer();
    if (items.value.length <= 1) {
        return;
    }
    timer = setInterval(() => {
        currentIndex.value = (currentIndex.value + 1) % items.value.length;
    }, FLIP_INTERVAL_MS);
}

function stopTimer() {
    if (timer != null) {
        clearInterval(timer);
        timer = null;
    }
}

async function load() {
    const collected: Item[] = [];

    if (props.includePortfolio) {
        // Portfolio total value.
        try {
            const summary = await portfolioApi.summary();
            if (summary?.totalValue != null) {
                collected.push({
                    kind: "portfolio",
                    label: `${t("marquee.portfolioValue")} ${formatMoney(summary.totalValue)}`,
                    percent: summary.total?.percent ?? null,
                });
            }
        } catch {
            /* silent */
        }
    }

    // Index quotes (canonical ids; a failing one is silently skipped).
    try {
        const [quotes, instruments] = await Promise.all([
            marketApi.quotes([...INDEX_IDS], prefs.displayCurrency).catch(() => []),
            marketApi.instruments([...INDEX_IDS]).catch(() => []),
        ]);
        const quoteMap = new Map(quotes.map((quote) => [quote.instrumentId, quote]));
        const instrumentMap = new Map(instruments.map((instrument) => [instrument.id, instrument]));
        INDEX_IDS.forEach((instrumentId) => {
            const q = quoteMap.get(instrumentId);
            if (q) {
                collected.push({
                    kind: "index",
                    instrumentId,
                    label: instrumentNameOrCode(instrumentId, instrumentMap.get(instrumentId)?.name),
                    percent: q.changePercent,
                });
            }
        });
    } catch {
        /* silent */
    }

    // Latest news headlines.
    try {
        const page = await newsApi.byCategory("general", 0, 6);
        page.content.forEach((n) => {
            collected.push({ kind: "news", label: n.title, newsId: n.id });
        });
    } catch {
        /* silent */
    }

    items.value = collected;
    currentIndex.value = 0;
    startTimer();
}

// Position of item `i` relative to the visible window. The item just before
// the current one slides up and out ("above"); everything else waits below.
// This makes the swap read as an upward page flip.
function posClass(i: number): "is-active" | "is-above" | "is-below" {
    if (i === currentIndex.value) {
        return "is-active";
    }
    const n = items.value.length;
    const prev = (currentIndex.value - 1 + n) % n;
    return i === prev ? "is-above" : "is-below";
}

// The router target for an item, so each marquee entry is a real link that
// supports middle-click / ⌘-click to open in a new tab. News → detail page,
// index → instrument page, portfolio → the portfolio page.
function linkFor(item: Item): RouteLocationRaw {
    if (item.kind === "news" && item.newsId) {
        return { name: "news-detail", params: { id: item.newsId } };
    }
    if (item.kind === "index" && item.instrumentId) {
        return { name: "instrument", params: { instrumentId: item.instrumentId } };
    }
    return { name: "portfolio" };
}

onMounted(load);
onBeforeUnmount(stopTimer);
// Re-fetch when the display currency changes so the marquee reflects the new currency immediately.
watch([() => prefs.displayCurrency, () => props.includePortfolio], load);
</script>

<template>
  <div
    v-if="items.length"
    class="marquee-flip relative h-8 min-w-0 overflow-hidden"
    role="marquee"
    :aria-label="props.includePortfolio ? t('marquee.portfolioValue') : t('market.title')"
    @mouseenter="stopTimer"
    @mouseleave="startTimer"
  >
    <!-- One-row window. Each item is absolutely stacked; only the current one
         is visible. Items below/above slide + fade through it as the index
         advances. -->
    <RouterLink
      v-for="(item, i) in items"
      :key="i"
      :to="linkFor(item)"
      class="marquee-item flex h-8 w-full items-center gap-1.5 truncate px-1 text-xs text-muted-foreground transition-colors hover:text-foreground"
      :class="posClass(i)"
      :aria-hidden="i !== currentIndex"
      :tabindex="i === currentIndex ? 0 : -1"
    >
      <Wallet v-if="item.kind === 'portfolio'" class="size-3.5 shrink-0 opacity-70" />
      <Newspaper v-else-if="item.kind === 'news'" class="size-3.5 shrink-0 opacity-70" />
      <component
        :is="(item.percent ?? 0) >= 0 ? TrendingUp : TrendingDown"
        v-else
        class="size-3.5 shrink-0 opacity-70"
      />
      <span class="truncate font-medium">{{ item.label }}</span>
      <span
        v-if="item.percent != null"
        class="shrink-0 tabular-nums"
        :class="item.percent >= 0 ? 'text-[var(--trend-up)]' : 'text-[var(--trend-down)]'"
      >
        {{ formatPercent(item.percent) }}
      </span>
    </RouterLink>
  </div>
</template>

<style scoped>
.marquee-flip {
  /* Establish a positioning context for the absolutely stacked items. */
  isolation: isolate;
}

.marquee-item {
  position: absolute;
  inset: 0;
  opacity: 0;
  pointer-events: none;
  transition:
    transform 0.4s cubic-bezier(0.4, 0, 0.2, 1),
    opacity 0.4s ease,
    color 0.15s ease;
}

/* Waiting items sit just below the one-row window. */
.marquee-item.is-below {
  transform: translateY(100%);
}

/* The current item fills the window. */
.marquee-item.is-active {
  transform: translateY(0);
  opacity: 1;
  pointer-events: auto;
}

/* The item whose turn just passed slides up and out the top — an upward flip. */
.marquee-item.is-above {
  transform: translateY(-100%);
}

@media (prefers-reduced-motion: reduce) {
  /* No slide/fade: the active item is shown instantly, others hidden. */
  .marquee-item {
    transition: color 0.15s ease;
    transform: none;
    opacity: 0;
  }
  .marquee-item.is-active {
    transform: none;
    opacity: 1;
  }
}
</style>
