<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import type { Money, TechnicalAnalysis } from "@/lib/types";
import { formatMoney, formatNumber } from "@/lib/format";
import MetricHelpLabel from "@/components/metrics/MetricHelpLabel.vue";
import TechnicalSignalPlot from "@/components/instrument/TechnicalSignalPlot.vue";

const props = defineProps<{
    analysis: TechnicalAnalysis | null;
    loading: boolean;
    currentPrice?: number | null;
}>();

const { t } = useI18n();

const movingAverageRows = computed(() => moneyRows(props.analysis?.movingAverages));
const exponentialMovingAverageRows = computed(() => moneyRows(props.analysis?.exponentialMovingAverages));
const rsiRows = computed(() => numberRows(props.analysis?.rsi));
const isAvailable = computed(() => props.analysis?.status === "AVAILABLE");
const message = computed(() => props.analysis?.warning ?? t("instrument.technicalUnavailable"));

function moneyRows(values: Record<string, Money> | undefined): Array<{ label: string; value: Money }> {
    if (values == null) {
        return [];
    }
    return Object.entries(values).map(([period, value]) => ({ label: period, value }));
}

function numberRows(values: Record<string, number> | undefined): Array<{ label: string; value: number }> {
    if (values == null) {
        return [];
    }
    return Object.entries(values).map(([period, value]) => ({ label: period, value }));
}
</script>

<template>
  <section>
    <div class="mb-2 flex items-baseline justify-between gap-4">
      <span class="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
        {{ $t("instrument.technicalAnalysis") }}
      </span>
      <div v-if="analysis?.asOf" class="flex items-center gap-2 text-xs tabular-nums text-muted-foreground">
        <span>{{ analysis.asOf }}</span>
      </div>
    </div>

    <div v-if="loading" class="skeleton h-32 rounded-lg" />

    <div v-else-if="isAvailable && analysis">
      <TechnicalSignalPlot :analysis="analysis" :current-price="currentPrice" />

      <div class="mt-6 grid gap-x-8 gap-y-5 sm:grid-cols-2">
        <section>
          <div class="mb-2 text-xs font-medium text-muted-foreground">
            <MetricHelpLabel label="MA" :description="t('analytics.technicalDescriptions.ma')" />
          </div>
          <div class="grid grid-cols-2 gap-x-5 gap-y-1.5">
            <div v-for="row in movingAverageRows" :key="row.label" class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">{{ `MA${row.label}` }}</span>
              <span class="text-base font-medium tabular-nums text-foreground">{{ formatMoney(row.value) }}</span>
            </div>
          </div>
        </section>

        <section>
          <div class="mb-2 text-xs font-medium text-muted-foreground">
            <MetricHelpLabel label="EMA" :description="t('analytics.technicalDescriptions.ema')" />
          </div>
          <div class="grid grid-cols-2 gap-x-5 gap-y-1.5">
            <div
              v-for="row in exponentialMovingAverageRows"
              :key="row.label"
              class="flex items-baseline justify-between gap-2"
            >
              <span class="text-sm text-muted-foreground">{{ `EMA${row.label}` }}</span>
              <span class="text-base font-medium tabular-nums text-foreground">{{ formatMoney(row.value) }}</span>
            </div>
          </div>
        </section>

        <section v-if="analysis.macd">
          <div class="mb-2 text-xs font-medium text-muted-foreground">
            <MetricHelpLabel label="MACD (12, 26, 9)" :description="t('analytics.technicalDescriptions.macd')" />
          </div>
          <div class="space-y-1.5">
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">{{ $t("instrument.macdLine") }}</span
              ><span class="text-base font-medium tabular-nums">{{ formatMoney(analysis.macd.line) }}</span>
            </div>
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">{{ $t("instrument.macdSignal") }}</span
              ><span class="text-base font-medium tabular-nums">{{ formatMoney(analysis.macd.signal) }}</span>
            </div>
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">{{ $t("instrument.macdHistogram") }}</span
              ><span class="text-base font-medium tabular-nums">{{ formatMoney(analysis.macd.histogram) }}</span>
            </div>
          </div>
        </section>

        <section>
          <div class="mb-2 text-xs font-medium text-muted-foreground">
            <MetricHelpLabel label="RSI" :description="t('analytics.technicalDescriptions.rsi')" />
          </div>
          <div class="space-y-1.5">
            <div v-for="row in rsiRows" :key="row.label" class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">{{ `RSI${row.label}` }}</span>
              <span class="text-base font-medium tabular-nums text-foreground">{{ formatNumber(row.value, 2) }}</span>
            </div>
          </div>
        </section>

        <section v-if="analysis.kdj">
          <div class="mb-2 text-xs font-medium text-muted-foreground">
            <MetricHelpLabel label="KDJ (9, 3, 3)" :description="t('analytics.technicalDescriptions.kdj')" />
          </div>
          <div class="space-y-1.5">
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">K</span
              ><span class="text-base font-medium tabular-nums">{{ formatNumber(analysis.kdj.k, 2) }}</span>
            </div>
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">D</span
              ><span class="text-base font-medium tabular-nums">{{ formatNumber(analysis.kdj.d, 2) }}</span>
            </div>
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">J</span
              ><span class="text-base font-medium tabular-nums">{{ formatNumber(analysis.kdj.j, 2) }}</span>
            </div>
          </div>
        </section>

        <section v-if="analysis.bollingerBands">
          <div class="mb-2 text-xs font-medium text-muted-foreground">
            <MetricHelpLabel
              :label="`${$t('instrument.bollingerBands')} (20, 2)`"
              :description="t('analytics.technicalDescriptions.bollinger')"
            />
          </div>
          <div class="space-y-1.5">
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">{{ $t("instrument.bollingerUpper") }}</span
              ><span class="text-base font-medium tabular-nums">{{ formatMoney(analysis.bollingerBands.upper) }}</span>
            </div>
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">{{ $t("instrument.bollingerMiddle") }}</span
              ><span class="text-base font-medium tabular-nums">{{ formatMoney(analysis.bollingerBands.middle) }}</span>
            </div>
            <div class="flex items-baseline justify-between gap-2">
              <span class="text-sm text-muted-foreground">{{ $t("instrument.bollingerLower") }}</span
              ><span class="text-base font-medium tabular-nums">{{ formatMoney(analysis.bollingerBands.lower) }}</span>
            </div>
          </div>
        </section>
      </div>
    </div>

    <p v-else class="text-sm text-muted-foreground">{{ message }}</p>
  </section>
</template>
