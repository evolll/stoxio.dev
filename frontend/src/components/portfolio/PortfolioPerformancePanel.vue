<script setup lang="ts">
import {useI18n} from 'vue-i18n'
import type {
  PerformanceMetric,
  PortfolioPerformance,
  PortfolioPerformanceWindow,
  PortfolioRiskContributor,
  PortfolioRiskContributorRole,
} from '@/lib/types'
import {trendClass} from '@/lib/format'

const props = defineProps<{
  result: PortfolioPerformance | null
  selectedWindow: PortfolioPerformanceWindow
  loading: boolean
  failed: boolean
}>()

const emit = defineEmits<{
  selectWindow: [window: PortfolioPerformanceWindow]
}>()

const {t} = useI18n()
const windows: PortfolioPerformanceWindow[] = ['ONE_YEAR', 'THREE_YEARS', 'ALL']

function formatRatio(metric: PerformanceMetric): string {
  return metric.value == null ? '--' : metric.value.toFixed(2)
}

function formatPercentage(metric: PerformanceMetric, signed = false): string {
  return formatValuePercentage(metric.value, signed)
}

function formatValuePercentage(value: number | null, signed = false): string {
  if (value == null) {
    return '--'
  }
  const percentage = value * 100
  const sign = signed && percentage > 0 ? '+' : ''
  return `${sign}${percentage.toFixed(2)}%`
}

function contributors(role: PortfolioRiskContributorRole): PortfolioRiskContributor[] {
  return props.result?.riskContributors.filter(contributor => contributor.role === role) ?? []
}

function instrumentCode(instrumentId: string): string {
  return instrumentId.split('.', 3)[2] ?? instrumentId
}
</script>

<template>
  <section class="mb-8" :aria-label="t('portfolio.performance.title')">
    <div class="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 class="text-[11px] font-semibold uppercase text-muted-foreground">
          {{ t('portfolio.performance.title') }}
        </h2>
        <p v-if="props.result?.dataDate" class="mt-1 text-xs text-muted-foreground">
          {{ t('portfolio.performance.asOf', {
            date: props.result.dataDate,
            count: props.result.performance.observationCount,
          }) }}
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
          :class="props.selectedWindow === window
            ? 'bg-background text-foreground'
            : 'text-muted-foreground hover:text-foreground'"
          :aria-selected="props.selectedWindow === window"
          role="tab"
          @click="emit('selectWindow', window)"
        >
          {{ t(`portfolio.performance.windows.${window}`) }}
        </button>
      </div>
    </div>

    <div v-if="props.loading" class="mt-5 grid grid-cols-2 gap-5 sm:grid-cols-3 lg:grid-cols-6">
      <div v-for="index in 9" :key="index" class="skeleton h-12 rounded" />
    </div>

    <template v-else-if="props.result">
      <div class="mt-5 grid grid-cols-2 gap-x-6 gap-y-5 sm:grid-cols-3 lg:grid-cols-6">
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.totalReturn') }}</div>
          <div
            class="mt-0.5 text-base font-semibold tabular-nums"
            :class="trendClass(props.result.performance.totalReturn.value)"
          >
            {{ formatPercentage(props.result.performance.totalReturn, true) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.annualizedReturn') }}</div>
          <div
            class="mt-0.5 text-base font-semibold tabular-nums"
            :class="trendClass(props.result.performance.annualizedReturn.value)"
          >
            {{ formatPercentage(props.result.performance.annualizedReturn, true) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.xirr') }}</div>
          <div
            class="mt-0.5 text-base font-semibold tabular-nums"
            :class="trendClass(props.result.moneyWeightedReturn.value)"
          >
            {{ formatValuePercentage(props.result.moneyWeightedReturn.value, true) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.volatility') }}</div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatPercentage(props.result.performance.volatility) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.maxDrawdown') }}</div>
          <div class="mt-0.5 text-base font-semibold tabular-nums text-[var(--trend-down)]">
            {{ formatPercentage(props.result.performance.drawdown.maximumDrawdown) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.sharpe') }}</div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(props.result.performance.sharpeRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.sortino') }}</div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(props.result.performance.sortinoRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.calmar') }}</div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatRatio(props.result.performance.calmarRatio) }}
          </div>
        </div>
        <div>
          <div class="text-xs text-muted-foreground">{{ t('portfolio.performance.cvar95') }}</div>
          <div class="mt-0.5 text-base font-semibold tabular-nums">
            {{ formatPercentage(props.result.performance.conditionalValueAtRisk95) }}
          </div>
        </div>
      </div>

      <div class="mt-5 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
        <span :class="props.result.status === 'AVAILABLE' ? '' : 'text-destructive'">
          {{ t(`portfolio.performance.status.${props.result.status}`) }}
        </span>
        <span>{{ t('portfolio.performance.method.MODIFIED_DIETZ_DAILY') }}</span>
        <span>{{ t(`instrument.performance.riskFree.${props.result.performance.riskFreeRateStatus}`) }}</span>
        <span v-if="props.result.moneyWeightedReturn.status !== 'AVAILABLE'">
          {{ t(`portfolio.performance.xirrStatus.${props.result.moneyWeightedReturn.status}`) }}
        </span>
      </div>

      <div
        v-if="props.result.riskContributors.length || props.result.correlations.length"
        class="mt-6 grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)]"
      >
        <section>
          <h3 class="text-xs font-semibold uppercase text-muted-foreground">
            {{ t('portfolio.performance.riskContributors') }}
          </h3>
          <div class="mt-3 space-y-3">
            <template v-for="role in (['CONCENTRATION', 'VOLATILITY', 'DRAWDOWN'] as PortfolioRiskContributorRole[])" :key="role">
              <div v-if="contributors(role).length">
                <div class="text-xs text-muted-foreground">
                  {{ t(`portfolio.performance.contributorRole.${role}`) }}
                </div>
                <div class="mt-1 flex flex-wrap gap-x-4 gap-y-1">
                  <span
                    v-for="contributor in contributors(role)"
                    :key="`${role}-${contributor.instrumentId}`"
                    class="text-sm tabular-nums"
                  >
                    <span class="font-mono">{{ instrumentCode(contributor.instrumentId) }}</span>
                    <span class="ml-1 text-muted-foreground">{{ contributor.valuePercent.toFixed(2) }}%</span>
                  </span>
                </div>
              </div>
            </template>
          </div>
        </section>

        <section v-if="props.result.correlations.length">
          <h3 class="text-xs font-semibold uppercase text-muted-foreground">
            {{ t('portfolio.performance.correlations') }}
          </h3>
          <div class="mt-3 grid gap-x-6 gap-y-2 sm:grid-cols-2">
            <div
              v-for="pair in props.result.correlations"
              :key="`${pair.firstInstrumentId}-${pair.secondInstrumentId}`"
              class="flex items-center justify-between gap-3 text-sm"
            >
              <span class="min-w-0 truncate font-mono">
                {{ instrumentCode(pair.firstInstrumentId) }} / {{ instrumentCode(pair.secondInstrumentId) }}
              </span>
              <span class="shrink-0 tabular-nums text-muted-foreground">
                {{ pair.correlation.toFixed(3) }}
              </span>
            </div>
          </div>
        </section>
      </div>
    </template>

    <p v-else-if="props.failed" class="mt-5 text-sm text-muted-foreground">
      {{ t('portfolio.performance.loadFailed') }}
    </p>
  </section>
</template>
