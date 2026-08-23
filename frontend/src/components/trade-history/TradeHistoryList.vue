<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import { RouterLink } from "vue-router";
import { TrendingDown, TrendingUp } from "lucide-vue-next";
import { Badge } from "@/components/ui/badge";
import { formatMoney, formatNumber } from "@/lib/format";
import { instrumentTypeKey, splitInstrumentId } from "@/lib/instrument";
import type { Instrument, TradeView } from "@/lib/types";

const props = defineProps<{
    trades: TradeView[];
    loading?: boolean;
    emptyText?: string;
    showInstrument?: boolean;
    instrumentMap?: Record<string, Instrument>;
}>();

const { t } = useI18n();

const sortedTrades = computed(() => {
    return [...props.trades].sort((left, right) => right.tradedAt.localeCompare(left.tradedAt));
});

function instrumentCode(instrumentId: string): string {
    return props.instrumentMap?.[instrumentId]?.code ?? splitInstrumentId(instrumentId).code;
}

function instrumentType(instrumentId: string): string {
    return props.instrumentMap?.[instrumentId]?.type ?? splitInstrumentId(instrumentId).type;
}

function instrumentName(instrumentId: string): string | null {
    return props.instrumentMap?.[instrumentId]?.name ?? null;
}

function instrumentLabel(instrumentId: string): string {
    return instrumentName(instrumentId) ?? instrumentCode(instrumentId);
}

function tradeAmount(trade: TradeView): string {
    return formatMoney(trade.amount);
}

function tradeQuantity(trade: TradeView): string {
    return trade.quantity == null ? "--" : formatNumber(trade.quantity, 2);
}

function tradePrice(trade: TradeView): string {
    return trade.price == null ? "--" : formatMoney(trade.price);
}

function directionKey(trade: TradeView): string {
    return directionLabelKey(trade.direction);
}

function directionLabelKey(direction: TradeView["direction"]): string {
    return direction === "BUY" ? "trade.buy" : "trade.sell";
}

function statusText(trade: TradeView): string {
    return t(`trade.status.${trade.status}`);
}

function directionClass(trade: TradeView): string {
    return trade.direction === "BUY" ? "text-[var(--trend-up)]" : "text-[var(--trend-down)]";
}

function tradeTime(trade: TradeView): string {
    return new Date(trade.tradedAt).toLocaleString(undefined, {
        year: "numeric",
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit",
        second: "2-digit",
    });
}
</script>

<template>
  <div class="@container overflow-hidden rounded-lg border border-border/60">
    <div
      class="hidden items-center gap-4 border-b border-border/60 bg-muted/30 px-3 py-2 text-[10px] font-medium uppercase tracking-wider text-muted-foreground @3xl:grid"
      :class="
        showInstrument
          ? '@3xl:grid-cols-[minmax(12rem,1fr)_9.5rem_6rem_7.5rem]'
          : '@3xl:grid-cols-[8rem_minmax(10rem,1fr)_6rem_7.5rem]'
      "
    >
      <span v-if="showInstrument">{{ t("tradeHistory.instrument") }}</span>
      <span v-else>{{ t("tradeHistory.direction") }}</span>
      <span class="text-left">{{ t("tradeHistory.date") }}</span>
      <span class="text-right">{{ t("tradeHistory.quantity") }}</span>
      <span class="text-right">{{ t("tradeHistory.amount") }}</span>
    </div>

    <div v-if="loading" class="space-y-2 px-3 py-3">
      <div v-for="row in 3" :key="row" class="h-10 skeleton rounded" />
    </div>

    <template v-else-if="sortedTrades.length">
      <div
        v-for="trade in sortedTrades"
        :key="trade.id"
        class="grid grid-cols-[minmax(0,1fr)_auto] gap-x-3 gap-y-1 border-b border-border/40 px-3 py-2 last:border-b-0 @3xl:items-center @3xl:gap-4"
        :class="
          showInstrument
            ? '@3xl:grid-cols-[minmax(12rem,1fr)_9.5rem_6rem_7.5rem]'
            : '@3xl:grid-cols-[8rem_minmax(10rem,1fr)_6rem_7.5rem]'
        "
      >
        <div v-if="showInstrument" class="col-start-1 row-start-1 min-w-0 @3xl:col-auto @3xl:row-auto">
          <div class="flex items-center gap-2">
            <RouterLink
              :to="{ name: 'instrument', params: { instrumentId: trade.instrumentId } }"
              class="truncate text-sm font-medium text-foreground hover:underline"
            >
              {{ instrumentLabel(trade.instrumentId) }}
            </RouterLink>
            <Badge v-if="instrumentType(trade.instrumentId)" variant="secondary" class="text-[10px]">
              {{ t(instrumentTypeKey(instrumentType(trade.instrumentId))) }}
            </Badge>
          </div>
          <div class="flex items-center gap-1 text-xs font-medium tabular-nums" :class="directionClass(trade)">
            <TrendingUp v-if="trade.direction === 'BUY'" class="size-3" />
            <TrendingDown v-else class="size-3" />
            <span class="truncate">
              {{ instrumentCode(trade.instrumentId) }} · {{ t(directionKey(trade)) }} · {{ statusText(trade) }}
            </span>
          </div>
        </div>
        <div v-else class="col-start-1 row-start-1 min-w-0 @3xl:col-auto @3xl:row-auto">
          <div class="flex items-center gap-1 text-sm font-semibold" :class="directionClass(trade)">
            <TrendingUp v-if="trade.direction === 'BUY'" class="size-4" />
            <TrendingDown v-else class="size-4" />
            <span>{{ t(directionKey(trade)) }}</span>
          </div>
          <div class="text-xs text-muted-foreground">{{ statusText(trade) }}</div>
        </div>

        <div class="col-span-2 row-start-2 min-w-0 text-left @3xl:col-auto @3xl:row-auto">
          <div class="truncate text-sm tabular-nums text-foreground">{{ tradeTime(trade) }}</div>
          <div class="text-xs tabular-nums text-muted-foreground">{{ tradePrice(trade) }}</div>
        </div>

        <span class="hidden truncate text-right text-sm tabular-nums text-foreground @3xl:block">{{
          tradeQuantity(trade)
        }}</span>
        <span
          class="col-start-2 row-start-1 truncate text-right text-sm font-semibold tabular-nums text-foreground @3xl:col-auto @3xl:row-auto"
          >{{ tradeAmount(trade) }}</span
        >
        <span class="col-span-2 row-start-3 text-xs tabular-nums text-muted-foreground @3xl:hidden">
          {{ t("tradeHistory.quantity") }}: {{ tradeQuantity(trade) }}
        </span>
      </div>
    </template>

    <p v-else class="px-3 py-6 text-center text-sm text-muted-foreground">
      {{ emptyText ?? t("tradeHistory.empty") }}
    </p>
  </div>
</template>
