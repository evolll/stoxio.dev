<script setup lang="ts">
import { computed } from "vue";
import type { FundConstituent } from "@/lib/types";
import { formatMoney, formatNumber, formatPercent, trendClass } from "@/lib/format";
import { Badge } from "@/components/ui/badge";

const props = defineProps<{
    constituents: FundConstituent[];
    loading: boolean;
}>();

const emit = defineEmits<{
    openConstituent: [instrumentId: string];
}>();

const disclosure = computed(() => props.constituents[0] ?? null);

function formatOptionalNumber(value: number | null, digits: number): string {
    return formatNumber(value, digits);
}

function weightBarWidth(value: number): string {
    return `${Math.min(Math.max(value, 0), 100)}%`;
}
</script>

<template>
  <section>
    <div class="mb-2 flex items-baseline justify-between gap-4">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ $t("instrument.fund.constituents") }}
      </span>
      <span v-if="disclosure" class="flex shrink-0 items-baseline gap-2 text-[11px] text-muted-foreground">
        <Badge variant="secondary" class="text-[10px]">
          {{
            disclosure.completeness === "FULL"
              ? $t("instrument.fund.fullComposition")
              : $t("instrument.fund.partialComposition")
          }}
        </Badge>
        <span class="tabular-nums">{{ disclosure.reportDate }}</span>
      </span>
    </div>

    <div v-if="constituents.length" class="overflow-x-auto rounded-lg border border-border/60">
      <div class="min-w-[800px]">
        <div
          class="grid grid-cols-[minmax(12rem,1fr)_6rem_5rem_6rem_6.5rem_7rem] items-baseline gap-4 border-b border-border/60 bg-muted/30 px-5 py-2 text-[10px] font-medium uppercase tracking-wider text-muted-foreground"
        >
          <span>{{ $t("instrument.fund.colName") }}</span>
          <span class="text-right">{{ $t("instrument.fund.colPrice") }}</span>
          <span class="text-right">{{ $t("instrument.fund.colChange") }}</span>
          <span class="text-right">{{ $t("instrument.fund.colWeight") }}</span>
          <span class="text-right">{{ $t("instrument.fund.colShares") }}</span>
          <span class="pr-1 text-right">{{ $t("instrument.fund.colMarketValue") }}</span>
        </div>

        <button
          v-for="holding in constituents"
          :key="holding.instrumentId"
          class="grid w-full grid-cols-[minmax(12rem,1fr)_6rem_5rem_6rem_6.5rem_7rem] items-center gap-4 border-b border-border/40 px-5 py-2.5 text-left transition-colors last:border-b-0 hover:bg-accent focus-visible:bg-accent focus-visible:outline-none"
          @click="emit('openConstituent', holding.instrumentId)"
        >
          <div class="min-w-0">
            <div class="truncate text-sm font-medium text-foreground">{{ holding.name ?? holding.code }}</div>
            <div class="text-xs text-muted-foreground tabular-nums">{{ holding.code }}</div>
          </div>
          <span class="text-right text-sm tabular-nums text-foreground">
            {{ holding.lastPrice != null ? formatMoney(holding.lastPrice) : "--" }}
          </span>
          <span class="text-right text-sm tabular-nums" :class="trendClass(holding.changePercent)">
            {{ formatPercent(holding.changePercent) }}
          </span>
          <span class="flex min-w-0 flex-col items-end gap-1">
            <span class="text-right text-sm font-semibold tabular-nums text-foreground">
              {{ formatNumber(holding.weightPercent, 2) }}%
            </span>
            <span class="h-1 w-full bg-muted/60">
              <span class="block h-full bg-primary/55" :style="{ width: weightBarWidth(holding.weightPercent) }" />
            </span>
          </span>
          <span class="text-right text-sm tabular-nums text-foreground">
            {{ formatOptionalNumber(holding.shares, 0) }}
          </span>
          <span class="pr-1 text-right text-sm tabular-nums text-foreground">
            {{ formatOptionalNumber(holding.marketValue, 2) }}
          </span>
        </button>
      </div>
    </div>

    <div v-else-if="loading" class="space-y-2">
      <div v-for="index in 4" :key="index" class="skeleton h-12 rounded-lg" />
    </div>

    <p v-else class="text-sm text-muted-foreground">{{ $t("instrument.fund.noConstituents") }}</p>
  </section>
</template>
