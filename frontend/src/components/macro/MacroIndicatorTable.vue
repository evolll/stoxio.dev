<script setup lang="ts">
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import type {MacroDataPoint} from '@/lib/types'
import {formatNumber} from '@/lib/format'
import {MACRO_INDICATORS, presentMacroPoint, type MacroDisplayPoint, type MacroIndicatorKey} from '@/lib/macro'

const props = defineProps<{
  points: MacroDataPoint[]
  selectedIndicator: MacroIndicatorKey
  loading: boolean
}>()

const emit = defineEmits<{
  select: [indicator: MacroIndicatorKey]
}>()

const {t} = useI18n()

interface IndicatorRow {
  key: MacroIndicatorKey
  label: string
  point: MacroDisplayPoint | null
}

const pointByIndicator = computed(() =>
  new Map(props.points.map((point) => [point.indicator, presentMacroPoint(point)])),
)

const rows = computed<IndicatorRow[]>(() => MACRO_INDICATORS.map((indicator) => ({
  key: indicator.key,
  label: t(`macro.indicators.${indicator.key}`),
  point: pointByIndicator.value.get(indicator.key) ?? null,
})))

function select(indicator: MacroIndicatorKey) {
  emit('select', indicator)
}
</script>

<template>
  <section class="min-w-0">
    <div class="flex items-start justify-between gap-3 px-1">
      <div>
        <h2 class="font-display text-base font-semibold text-foreground">{{ t('macro.indicatorTable') }}</h2>
        <p class="mt-1 text-xs text-muted-foreground">{{ t('macro.indicatorTableSubtitle') }}</p>
      </div>
      <span class="shrink-0 text-xs text-muted-foreground">{{ t('macro.indicatorCount', {count: props.points.length}) }}</span>
    </div>

    <div v-if="props.loading" class="flex min-h-72 items-center justify-center text-sm text-muted-foreground">
      {{ t('common.loading') }}
    </div>

    <div v-else class="mt-4 grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3">
      <button
        v-for="row in rows"
        :key="row.key"
        type="button"
        class="row-hover min-w-0 rounded-lg bg-muted/20 px-3 py-3 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        :class="props.selectedIndicator === row.key ? 'bg-accent text-accent-foreground' : ''"
        :aria-pressed="props.selectedIndicator === row.key"
        @click="select(row.key)"
      >
        <div class="flex items-center justify-between gap-2">
          <span class="truncate text-sm font-medium text-foreground">{{ row.label }}</span>
          <span
            class="size-1.5 shrink-0 rounded-full"
            :class="row.point ? 'bg-[var(--trend-down)]' : 'bg-border'"
            :title="row.point ? t('macro.statusAvailable') : t('macro.statusUnavailable')"
            aria-hidden="true"
          />
        </div>
        <div class="mt-3 flex items-baseline justify-between gap-2">
          <span v-if="row.point" class="font-mono text-base font-semibold tabular-nums text-foreground">
            {{ formatNumber(row.point.value, 2) }}
            <span v-if="row.point.unit" class="ml-1 text-xs font-normal text-muted-foreground">{{ row.point.unit }}</span>
          </span>
          <span v-else class="text-base font-semibold text-muted-foreground">--</span>
          <span class="shrink-0 text-[11px] tabular-nums text-muted-foreground">{{ row.point?.date ?? '--' }}</span>
        </div>
        <span class="mt-1 block text-[11px] uppercase tracking-wider text-muted-foreground">{{ row.key }}</span>
      </button>
    </div>
  </section>
</template>
