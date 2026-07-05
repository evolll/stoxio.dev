<script setup lang="ts">
import type {FundValuation} from '@/lib/types'
import {formatMoney, formatNumber, formatPercent, trendClass} from '@/lib/format'

defineProps<{
  valuation: FundValuation
}>()
</script>

<template>
  <section>
    <div class="mb-2">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ $t('instrument.fund.valuation') }}
      </span>
    </div>

    <div class="space-y-1.5 rounded-xl bg-muted/40 px-4 py-3">
      <div class="flex items-baseline justify-between gap-4">
        <span class="text-sm text-muted-foreground">
          {{ $t('instrument.fund.nav') }}<template v-if="valuation.navDate"> · {{ valuation.navDate }}</template>
        </span>
        <span class="text-sm font-semibold tabular-nums text-foreground">
          {{ formatMoney(valuation.publishedNav) }}
        </span>
      </div>

      <div v-if="valuation.upstreamEstimate != null" class="flex items-baseline justify-between gap-4">
        <span class="text-sm text-muted-foreground">{{ $t('instrument.fund.upstreamEstimate') }}</span>
        <div class="flex items-baseline gap-2">
          <span class="text-sm font-semibold tabular-nums text-foreground">
            {{ formatMoney(valuation.upstreamEstimate) }}
          </span>
          <span class="text-sm tabular-nums" :class="trendClass(valuation.upstreamEstimatePercent)">
            {{ formatPercent(valuation.upstreamEstimatePercent) }}
          </span>
        </div>
      </div>

      <div v-if="valuation.selfEstimate != null" class="flex items-baseline justify-between gap-4">
        <span class="text-sm text-muted-foreground">{{ $t('instrument.fund.selfEstimate') }}</span>
        <div class="flex items-baseline gap-2">
          <span class="text-sm font-semibold tabular-nums text-foreground">
            {{ formatMoney(valuation.selfEstimate) }}
          </span>
          <span class="text-sm tabular-nums" :class="trendClass(valuation.selfEstimatePercent)">
            {{ formatPercent(valuation.selfEstimatePercent) }}
          </span>
        </div>
      </div>

      <p v-if="valuation.selfEstimate != null" class="text-[10px] text-muted-foreground">
        {{ $t('instrument.fund.coverage', {percent: formatNumber(valuation.constituentCoverage, 1)}) }}
      </p>
    </div>
  </section>
</template>
