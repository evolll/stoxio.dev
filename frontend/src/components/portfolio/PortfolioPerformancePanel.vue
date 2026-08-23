<script setup lang="ts">
import { computed, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { marketApi } from "@/lib/services";
import type {
    PerformanceMetric,
    PortfolioPerformance,
    PortfolioPerformanceWindow,
    PortfolioRiskContributor,
    PortfolioRiskContributorRole,
} from "@/lib/types";
import { trendClass } from "@/lib/format";
import { instrumentNameOrCode, splitInstrumentId } from "@/lib/instrument";
import MetricHelpLabel from "@/components/metrics/MetricHelpLabel.vue";
import PerformanceProfile from "@/components/performance/PerformanceProfile.vue";
import CorrelationHeatmap from "@/components/portfolio/CorrelationHeatmap.vue";
import PortfolioValueChart from "@/components/portfolio/PortfolioValueChart.vue";

const props = defineProps<{
    result: PortfolioPerformance | null;
    selectedWindow: PortfolioPerformanceWindow;
    loading: boolean;
    failed: boolean;
}>();

const emit = defineEmits<{
    selectWindow: [window: PortfolioPerformanceWindow];
}>();

const { t } = useI18n();
const windows: PortfolioPerformanceWindow[] = ["ONE_YEAR", "THREE_YEARS", "ALL"];
const instrumentNames = shallowRef(new Map<string, string>());
let instrumentMetadataRequest = 0;

function formatRatio(metric: PerformanceMetric): string {
    return metric.value == null ? "--" : metric.value.toFixed(2);
}

function formatPercentage(metric: PerformanceMetric, signed = false): string {
    return formatValuePercentage(metric.value, signed);
}

function formatValuePercentage(value: number | null, signed = false): string {
    if (value == null) {
        return "--";
    }
    const percentage = value * 100;
    const sign = signed && percentage > 0 ? "+" : "";
    return `${sign}${percentage.toFixed(2)}%`;
}

function contributors(role: PortfolioRiskContributorRole): PortfolioRiskContributor[] {
    return props.result?.riskContributors.filter((contributor) => contributor.role === role) ?? [];
}

function instrumentCode(instrumentId: string): string {
    return splitInstrumentId(instrumentId).code;
}

const riskInstrumentIds = computed(() => {
    const ids = new Set<string>();
    for (const contributor of props.result?.riskContributors ?? []) {
        ids.add(contributor.instrumentId);
    }
    for (const correlation of props.result?.correlations ?? []) {
        ids.add(correlation.firstInstrumentId);
        ids.add(correlation.secondInstrumentId);
    }
    return [...ids];
});

function instrumentName(instrumentId: string): string {
    return instrumentNameOrCode(instrumentId, instrumentNames.value.get(instrumentId));
}

watch(
    riskInstrumentIds,
    async (ids) => {
        const request = ++instrumentMetadataRequest;
        instrumentNames.value = new Map();
        if (!ids.length) {
            return;
        }
        const instruments = await marketApi.instruments(ids).catch(() => []);
        if (request !== instrumentMetadataRequest) {
            return;
        }
        instrumentNames.value = new Map(
            instruments
                .filter((instrument) => instrument.name.trim())
                .map((instrument) => [instrument.id, instrument.name]),
        );
    },
    { immediate: true },
);

function contributorWidth(role: PortfolioRiskContributorRole, valuePercent: number): string {
    const maximum = Math.max(...contributors(role).map((contributor) => Math.abs(contributor.valuePercent)), 0.01);
    return `${Math.max((Math.abs(valuePercent) / maximum) * 100, 2)}%`;
}

function contributorBarClass(role: PortfolioRiskContributorRole): string {
    if (role === "DRAWDOWN") {
        return "bg-destructive/75";
    }
    if (role === "VOLATILITY") {
        return "bg-amber-500/70";
    }
    return "bg-primary/70";
}
</script>

<template>
  <section class="mb-8" :aria-label="t('portfolio.performance.title')">
    <div class="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 class="text-[11px] font-semibold uppercase text-muted-foreground">
          {{ t("portfolio.performance.title") }}
        </h2>
        <p v-if="props.result?.dataDate" class="mt-1 text-xs text-muted-foreground">
          {{
            t("portfolio.performance.asOf", {
              date: props.result.dataDate,
            })
          }}
        </p>
      </div>

      <div
        class="flex items-center rounded-md bg-muted/50 p-0.5"
        role="tablist"
        :aria-label="t('portfolio.performance.window')"
      >
        <button
          v-for="window in windows"
          :key="window"
          type="button"
          class="min-w-16 rounded px-2.5 py-1.5 text-xs font-medium transition-colors"
          :class="
            props.selectedWindow === window
              ? 'bg-background text-foreground'
              : 'text-muted-foreground hover:text-foreground'
          "
          :aria-selected="props.selectedWindow === window"
          role="tab"
          @click="emit('selectWindow', window)"
        >
          {{ t(`portfolio.performance.windows.${window}`) }}
        </button>
      </div>
    </div>

    <PortfolioValueChart
      :points="props.result?.valuationSeries ?? []"
      :currency="props.result?.displayCurrency ?? ''"
      :loading="props.loading"
    />

    <div v-if="props.loading" class="mt-5 grid grid-cols-2 gap-5 sm:grid-cols-3 lg:grid-cols-6">
      <div v-for="index in 9" :key="index" class="skeleton h-12 rounded" />
    </div>

    <template v-else-if="props.result">
      <div class="mt-5">
        <PerformanceProfile
          :performance="props.result.performance"
          :money-weighted-return="props.result.moneyWeightedReturn.value"
        />
      </div>

      <div class="mt-6 grid grid-cols-2 gap-x-6 gap-y-5 sm:grid-cols-3 lg:grid-cols-6">
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.totalReturn')"
              :description="t('analytics.descriptions.timeWeightedReturn')"
            />
          </div>
          <div
            class="mt-0.5 text-base font-semibold tabular-nums"
            :class="trendClass(props.result.performance.totalReturn.value)"
          >
            {{ formatPercentage(props.result.performance.totalReturn, true) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.annualizedReturn')"
              :description="t('analytics.descriptions.annualizedTimeWeightedReturn')"
            />
          </div>
          <div
            class="mt-0.5 text-base font-semibold tabular-nums"
            :class="trendClass(props.result.performance.annualizedReturn.value)"
          >
            {{ formatPercentage(props.result.performance.annualizedReturn, true) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.xirr')"
              :description="t('analytics.descriptions.moneyWeightedReturn')"
            />
          </div>
          <div
            class="mt-0.5 text-base font-semibold tabular-nums"
            :class="trendClass(props.result.moneyWeightedReturn.value)"
          >
            {{ formatValuePercentage(props.result.moneyWeightedReturn.value, true) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.volatility')"
              :description="t('analytics.descriptions.volatility')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatPercentage(props.result.performance.volatility) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.maxDrawdown')"
              :description="t('analytics.descriptions.maximumDrawdown')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums text-[var(--trend-down)]">
            {{ formatPercentage(props.result.performance.drawdown.maximumDrawdown) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.sharpe')"
              :description="t('analytics.descriptions.sharpe')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(props.result.performance.sharpeRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.sortino')"
              :description="t('analytics.descriptions.sortino')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(props.result.performance.sortinoRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.calmar')"
              :description="t('analytics.descriptions.calmar')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(props.result.performance.calmarRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.cvar95')"
              :description="t('analytics.descriptions.cvar95')"
            />
          </div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatPercentage(props.result.performance.conditionalValueAtRisk95) }}
          </div>
        </div>
      </div>

      <div class="mt-5 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
        <span :class="props.result.status === 'AVAILABLE' ? '' : 'text-destructive'">
          {{ t(`portfolio.performance.status.${props.result.status}`) }}
        </span>
        <span>{{ t("portfolio.performance.method.MODIFIED_DIETZ_DAILY") }}</span>
        <span>{{ t(`instrument.performance.riskFree.${props.result.performance.riskFreeRateStatus}`) }}</span>
        <span v-if="props.result.moneyWeightedReturn.status !== 'AVAILABLE'">
          {{ t(`portfolio.performance.xirrStatus.${props.result.moneyWeightedReturn.status}`) }}
        </span>
      </div>

      <div
        v-if="props.result.riskContributors.length || props.result.correlations.length"
        class="mt-6 grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)]"
      >
        <section v-if="props.result.riskContributors.length">
          <h3 class="text-xs font-semibold uppercase text-muted-foreground">
            <MetricHelpLabel
              :label="t('portfolio.performance.riskContributors')"
              :description="t('analytics.descriptions.riskContributors')"
            />
          </h3>
          <div class="mt-3 space-y-4">
            <template
              v-for="role in ['CONCENTRATION', 'VOLATILITY', 'DRAWDOWN'] as PortfolioRiskContributorRole[]"
              :key="role"
            >
              <div v-if="contributors(role).length">
                <div class="text-xs text-muted-foreground">
                  {{ t(`portfolio.performance.contributorRole.${role}`) }}
                </div>
                <div class="mt-1.5 space-y-1.5">
                  <div
                    v-for="contributor in contributors(role)"
                    :key="`${role}-${contributor.instrumentId}`"
                    class="grid grid-cols-[minmax(7rem,0.85fr)_minmax(0,1fr)_4rem] items-center gap-2"
                  >
                    <div class="min-w-0">
                      <div class="truncate text-xs text-foreground">{{ instrumentName(contributor.instrumentId) }}</div>
                      <div class="truncate font-mono text-[10px] text-muted-foreground">
                        {{ instrumentCode(contributor.instrumentId) }}
                      </div>
                    </div>
                    <span class="h-1.5 bg-muted/55">
                      <span
                        class="block h-full"
                        :class="contributorBarClass(role)"
                        :style="{ width: contributorWidth(role, contributor.valuePercent) }"
                      />
                    </span>
                    <span class="text-right text-xs tabular-nums text-muted-foreground">
                      {{ contributor.valuePercent.toFixed(2) }}%
                    </span>
                  </div>
                </div>
              </div>
            </template>
          </div>
        </section>

        <CorrelationHeatmap
          v-if="props.result.correlations.length"
          :correlations="props.result.correlations"
          :instrument-names="instrumentNames"
        />
      </div>
    </template>

    <p v-else-if="props.failed" class="mt-5 text-sm text-muted-foreground">
      {{ t("portfolio.performance.loadFailed") }}
    </p>
  </section>
</template>
