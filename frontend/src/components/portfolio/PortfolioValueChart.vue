<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import type { Candle, PortfolioValuationPoint } from "@/lib/types";
import PriceChart from "@/components/PriceChart.vue";

const props = withDefaults(
    defineProps<{
        points: readonly PortfolioValuationPoint[];
        currency: string;
        loading?: boolean;
        height?: number;
    }>(),
    { loading: false, height: 320 },
);

const { t } = useI18n();
const candles = computed<Candle[]>(() =>
    props.points.map((point) => ({
        date: point.date,
        barAt: `${point.date}T00:00:00Z`,
        period: "DAILY",
        open: point.totalValue.amount,
        high: point.totalValue.amount,
        low: point.totalValue.amount,
        close: point.totalValue.amount,
        volume: 0,
        currency: point.totalValue.currency,
    })),
);
</script>

<template>
  <section v-if="loading || candles.length" class="mt-5" :aria-label="t('portfolio.performance.valueHistory')">
    <div class="mb-2 flex min-h-5 items-center justify-between gap-3">
      <h3 class="text-xs font-semibold uppercase text-muted-foreground">
        {{ t("portfolio.performance.valueHistory") }}
      </h3>
      <span v-if="currency" class="text-xs text-muted-foreground">{{ currency }}</span>
    </div>
    <div v-if="loading" class="skeleton rounded-lg" :style="{ height: `${height}px` }" />
    <PriceChart v-else bare :candles="candles" :height="height" />
  </section>
</template>
