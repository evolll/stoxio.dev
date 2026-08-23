<script setup lang="ts">
import type { FundValuation } from "@/lib/types";
import { formatMoney, formatNumber, formatPercent, trendClass } from "@/lib/format";

const props = withDefaults(
    defineProps<{
        valuation: FundValuation | null;
        loading?: boolean;
    }>(),
    {
        loading: false,
    },
);
</script>

<template>
  <section>
    <div class="mb-2">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ $t("instrument.fund.valuation") }}
      </span>
    </div>

    <div v-if="props.loading" class="space-y-2 rounded-xl bg-muted/40 px-4 py-4">
      <div class="skeleton h-5 rounded" />
      <div class="skeleton h-5 rounded" />
      <div class="skeleton h-5 rounded" />
    </div>

    <div v-else-if="props.valuation" class="space-y-1.5 rounded-xl bg-muted/40 px-4 py-3">
      <div class="flex items-baseline justify-between gap-4">
        <span class="text-sm text-muted-foreground">
          {{ $t("instrument.fund.nav")
          }}<template v-if="props.valuation.navDate"> · {{ props.valuation.navDate }}</template>
        </span>
        <span class="text-sm font-semibold tabular-nums text-foreground">
          {{ formatMoney(props.valuation.publishedNav) }}
        </span>
      </div>

      <div v-if="props.valuation.upstreamEstimate != null" class="flex items-baseline justify-between gap-4">
        <span class="text-sm text-muted-foreground">{{ $t("instrument.fund.upstreamEstimate") }}</span>
        <div class="flex items-baseline gap-2">
          <span class="text-sm font-semibold tabular-nums text-foreground">
            {{ formatMoney(props.valuation.upstreamEstimate) }}
          </span>
          <span class="text-sm tabular-nums" :class="trendClass(props.valuation.upstreamEstimatePercent)">
            {{ formatPercent(props.valuation.upstreamEstimatePercent) }}
          </span>
        </div>
      </div>

      <div v-if="props.valuation.selfEstimate != null" class="flex items-baseline justify-between gap-4">
        <span class="text-sm text-muted-foreground">{{ $t("instrument.fund.selfEstimate") }}</span>
        <div class="flex items-baseline gap-2">
          <span class="text-sm font-semibold tabular-nums text-foreground">
            {{ formatMoney(props.valuation.selfEstimate) }}
          </span>
          <span class="text-sm tabular-nums" :class="trendClass(props.valuation.selfEstimatePercent)">
            {{ formatPercent(props.valuation.selfEstimatePercent) }}
          </span>
        </div>
      </div>

      <p v-if="props.valuation.selfEstimate != null" class="text-[10px] text-muted-foreground">
        {{ $t("instrument.fund.coverage", { percent: formatNumber(props.valuation.constituentCoverage, 1) }) }}
      </p>
    </div>

    <p v-else class="rounded-xl bg-muted/40 px-4 py-3 text-sm text-muted-foreground">
      {{ $t("instrument.fund.noValuation") }}
    </p>
  </section>
</template>
