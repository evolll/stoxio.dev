<script setup lang="ts">
import { shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { marketApi } from "@/lib/services";
import type { InstrumentPerformance, InstrumentPerformanceWindow, PerformanceMetric } from "@/lib/types";
import { trendClass } from "@/lib/format";
import MetricHelpLabel from "@/components/metrics/MetricHelpLabel.vue";
import PerformanceProfile from "@/components/performance/PerformanceProfile.vue";

const props = defineProps<{
    instrumentId: string;
}>();

const { t } = useI18n();
const windows: InstrumentPerformanceWindow[] = ["THREE_MONTHS", "ONE_YEAR", "THREE_YEARS"];
const selectedWindow = shallowRef<InstrumentPerformanceWindow>("ONE_YEAR");
const result = shallowRef<InstrumentPerformance | null>(null);
const loading = shallowRef(false);
const failed = shallowRef(false);

watch(
    [() => props.instrumentId, selectedWindow],
    async ([instrumentId, window], _, onCleanup) => {
        const controller = new AbortController();
        onCleanup(() => controller.abort());
        loading.value = true;
        failed.value = false;
        try {
            result.value = await marketApi.instrumentPerformance(instrumentId, window, controller.signal);
        } catch {
            if (!controller.signal.aborted) {
                result.value = null;
                failed.value = true;
            }
        } finally {
            if (!controller.signal.aborted) {
                loading.value = false;
            }
        }
    },
    { immediate: true },
);

function formatRatio(metric: PerformanceMetric): string {
    return metric.value == null ? "--" : metric.value.toFixed(2);
}

function formatPercentage(metric: PerformanceMetric, signed = false): string {
    if (metric.value == null) {
        return "--";
    }
    const value = metric.value * 100;
    const sign = signed && value > 0 ? "+" : "";
    return `${sign}${value.toFixed(2)}%`;
}
</script>

<template>
  <section>
    <div class="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 class="text-[11px] font-semibold uppercase text-muted-foreground">
          {{ t("instrument.performance.title") }}
        </h2>
        <p v-if="result" class="mt-1 text-xs text-muted-foreground">
          {{ t("instrument.performance.asOf", { date: result.dataDate, count: result.performance.observationCount }) }}
        </p>
      </div>
      <div
        class="flex items-center rounded-md bg-muted/50 p-0.5"
        role="tablist"
        :aria-label="t('instrument.performance.window')"
      >
        <button
          v-for="window in windows"
          :key="window"
          type="button"
          class="min-w-16 rounded px-2.5 py-1.5 text-xs font-medium transition-colors"
          :class="
            selectedWindow === window ? 'bg-background text-foreground' : 'text-muted-foreground hover:text-foreground'
          "
          :aria-selected="selectedWindow === window"
          role="tab"
          @click="selectedWindow = window"
        >
          {{ t(`instrument.performance.windows.${window}`) }}
        </button>
      </div>
    </div>

    <div v-if="loading" class="mt-4 grid grid-cols-2 gap-4 sm:grid-cols-4">
      <div v-for="index in 8" :key="index" class="skeleton h-12 rounded" />
    </div>

    <div v-else-if="result" class="mt-4">
      <PerformanceProfile :performance="result.performance" />

      <div class="mt-5 grid grid-cols-2 gap-x-5 gap-y-4 sm:grid-cols-4">
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('instrument.performance.totalReturn')"
              :description="t('analytics.descriptions.totalReturn')"
            />
          </div>
          <div
            class="mt-0.5 text-base font-semibold tabular-nums"
            :class="trendClass(result.performance.totalReturn.value)"
          >
            {{ formatPercentage(result.performance.totalReturn, true) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('instrument.performance.annualizedReturn')"
              :description="t('analytics.descriptions.annualizedReturn')"
            />
          </div>
          <div
            class="mt-0.5 text-base font-semibold tabular-nums"
            :class="trendClass(result.performance.annualizedReturn.value)"
          >
            {{ formatPercentage(result.performance.annualizedReturn, true) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('instrument.performance.volatility')"
              :description="t('analytics.descriptions.volatility')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatPercentage(result.performance.volatility) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('instrument.performance.maxDrawdown')"
              :description="t('analytics.descriptions.maximumDrawdown')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums text-[var(--trend-down)]">
            {{ formatPercentage(result.performance.drawdown.maximumDrawdown) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('instrument.performance.sharpe')"
              :description="t('analytics.descriptions.sharpe')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(result.performance.sharpeRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('instrument.performance.sortino')"
              :description="t('analytics.descriptions.sortino')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(result.performance.sortinoRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('instrument.performance.calmar')"
              :description="t('analytics.descriptions.calmar')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(result.performance.calmarRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('instrument.performance.cvar95')"
              :description="t('analytics.descriptions.cvar95')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatPercentage(result.performance.conditionalValueAtRisk95) }}
          </div>
        </div>
      </div>

      <div class="mt-4 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
        <span
          class="inline-flex items-center gap-1.5"
          :class="result.seriesStatus === 'AVAILABLE' ? '' : 'text-destructive'"
        >
          <span class="size-1.5 rounded-full bg-current" />
          {{ t(`instrument.performance.seriesStatus.${result.seriesStatus}`) }}
        </span>
        <span>{{ t(`instrument.performance.riskFree.${result.performance.riskFreeRateStatus}`) }}</span>
        <span v-if="result.performance.startDate && result.performance.endDate">
          {{ result.performance.startDate }} - {{ result.performance.endDate }}
        </span>
      </div>
    </div>

    <p v-else-if="failed" class="mt-4 text-sm text-muted-foreground">
      {{ t("instrument.performance.loadFailed") }}
    </p>
  </section>
</template>
