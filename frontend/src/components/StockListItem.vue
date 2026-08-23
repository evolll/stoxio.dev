<script setup lang="ts">
// Unified stock list item for positions and watchlist.
// 'compact' mode: used in right panel (less columns).
// 'full' mode: used in portfolio page (all columns).
import { computed, ref } from "vue";
import { RouterLink } from "vue-router";
import type { RouteLocationRaw } from "vue-router";
import { useI18n } from "vue-i18n";
import type { Candle, Money } from "@/lib/types";
import { formatMoney, formatNumber, formatPercent, formatSignedMoney, trendClass } from "@/lib/format";
import SparkLine from "./SparkLine.vue";

import { splitInstrumentId } from "@/lib/instrument";

const { t } = useI18n();

const props = withDefaults(
    defineProps<{
        instrumentId: string;
        name?: string;
        price: number | Money | null | undefined;
        changePercent: number | null | undefined;
        candles?: Candle[];
        quantity?: number | null;
        marketValue?: number | Money | null;
        profitLoss?: number | Money | null;
        profitLossPercent?: number | null;
        /** Compact mode: hide qty column, smaller sparkline. */
        compact?: boolean;
        /**
         * Controlled P/L display mode: 'today' (single-day change) or 'total'
         * (overall return). When omitted, the row toggles its own local state.
         */
        pnlMode?: "today" | "total";
        /**
         * When set, the row renders as a real router link (an `<a href>`) to this
         * target, so middle-click / ⌘-click / right-click can open the detail page
         * in a new tab. When omitted, the row stays a plain button that emits
         * `click` for callers that handle navigation themselves.
         */
        to?: RouteLocationRaw;
    }>(),
    {
        name: undefined,
        candles: undefined,
        quantity: undefined,
        marketValue: undefined,
        profitLoss: undefined,
        profitLossPercent: undefined,
        compact: false,
        pnlMode: undefined,
        to: undefined,
    },
);

defineEmits<{
    click: [];
}>();

// Local toggle, used only when the parent doesn't control the mode.
const localTotal = ref(false);
const showTotal = computed(() => (props.pnlMode ? props.pnlMode === "total" : localTotal.value));
</script>

<template>
  <component
    :is="to ? RouterLink : 'button'"
    :to="to"
    class="row-hover block w-full rounded-lg px-2 py-2 text-left transition-colors"
    @click="$emit('click')"
  >
    <div class="flex min-w-0 items-start justify-between gap-3 sm:hidden">
      <div class="min-w-0">
        <div class="truncate text-base font-semibold tracking-tight text-foreground">
          {{ splitInstrumentId(instrumentId).code }}
        </div>
        <div class="truncate text-sm text-muted-foreground">{{ name || "—" }}</div>
      </div>
      <div class="shrink-0 text-right">
        <div class="text-base font-medium tabular-nums text-foreground">{{ formatMoney(price) }}</div>
        <div class="text-sm font-medium tabular-nums" :class="trendClass(changePercent)">
          {{ formatPercent(changePercent) }}
        </div>
      </div>
    </div>

    <div v-if="quantity != null" class="mt-2 grid grid-cols-3 gap-2 sm:hidden">
      <div class="min-w-0">
        <div class="text-[10px] text-muted-foreground">{{ t("common.qty") }}</div>
        <div class="truncate text-sm tabular-nums text-foreground">{{ formatNumber(quantity, 0) }}</div>
      </div>
      <div class="min-w-0 text-right">
        <div class="text-[10px] text-muted-foreground">{{ t("common.value") }}</div>
        <div class="truncate text-sm font-medium tabular-nums text-foreground">{{ formatMoney(marketValue) }}</div>
      </div>
      <div class="min-w-0 text-right">
        <div class="text-[10px] text-muted-foreground">{{ showTotal ? t("common.total") : t("common.today") }}</div>
        <div
          class="truncate text-sm font-medium tabular-nums"
          :class="trendClass(showTotal ? profitLossPercent : changePercent)"
        >
          {{ formatPercent(showTotal ? profitLossPercent : changePercent) }}
        </div>
      </div>
    </div>

    <div class="hidden min-w-0 items-center sm:flex" :class="compact ? 'gap-1.5' : 'gap-2'">
      <!-- Symbol + Name -->
      <div class="min-w-0 shrink-0" :class="compact ? 'w-20' : 'w-28'">
        <div class="text-base font-semibold tracking-tight text-foreground">
          {{ splitInstrumentId(instrumentId).code }}
        </div>
        <div class="truncate text-sm text-muted-foreground">{{ name || "—" }}</div>
      </div>

      <!-- Sparkline -->
      <SparkLine
        v-if="candles && candles.length > 1"
        :candles="candles"
        :width="compact ? 36 : 48"
        :height="compact ? 18 : 22"
      />
      <div v-else :class="compact ? 'w-9' : 'w-12'" class="shrink-0" />

      <!-- Position mode -->
      <template v-if="quantity != null">
        <!-- Qty (hidden in compact) -->
        <div v-if="!compact" class="w-12 shrink-0 text-right">
          <div class="text-[10px] text-muted-foreground">{{ t("common.qty") }}</div>
          <div class="text-sm tabular-nums text-foreground">{{ formatNumber(quantity, 0) }}</div>
        </div>

        <!-- Market Value -->
        <div class="min-w-0 flex-1 text-right">
          <div v-if="!compact" class="text-[10px] text-muted-foreground">{{ t("common.value") }}</div>
          <div class="truncate text-sm font-medium tabular-nums text-foreground">{{ formatMoney(marketValue) }}</div>
        </div>

        <!-- P/L (toggleable; controlled by parent when pnlMode is set) -->
        <div class="w-20 shrink-0 text-right">
          <button
            class="text-[10px] text-muted-foreground transition-colors"
            :class="pnlMode ? 'cursor-default' : 'hover:text-foreground'"
            :disabled="!!pnlMode"
            @click.stop.prevent="!pnlMode && (localTotal = !localTotal)"
          >
            {{ showTotal ? t("common.total") : t("common.today") }}
          </button>
          <template v-if="showTotal">
            <div class="text-sm font-medium tabular-nums" :class="trendClass(profitLossPercent)">
              {{ formatPercent(profitLossPercent) }}
            </div>
            <div v-if="!compact" class="text-[10px] tabular-nums text-muted-foreground">
              {{ formatSignedMoney(profitLoss) }}
            </div>
          </template>
          <template v-else>
            <div class="text-sm font-medium tabular-nums" :class="trendClass(changePercent)">
              {{ formatPercent(changePercent) }}
            </div>
          </template>
        </div>
      </template>

      <!-- Watchlist mode -->
      <template v-else>
        <div class="flex-1" />
        <div class="shrink-0 text-right">
          <div class="text-sm font-medium tabular-nums text-foreground">{{ formatMoney(price) }}</div>
          <div class="text-sm font-medium tabular-nums" :class="trendClass(changePercent)">
            {{ formatPercent(changePercent) }}
          </div>
        </div>
      </template>
    </div>
  </component>
</template>
