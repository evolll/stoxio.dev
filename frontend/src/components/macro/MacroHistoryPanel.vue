<script setup lang="ts">
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import type {MacroDataPoint} from '@/lib/types'
import {formatNumber} from '@/lib/format'
import {presentMacroPoint, type MacroIndicatorKey} from '@/lib/macro'
import {Badge} from '@/components/ui/badge'

const props = defineProps<{
  indicator: MacroIndicatorKey
  point: MacroDataPoint | null
  history: MacroDataPoint[]
  loading: boolean
}>()

const {t} = useI18n()

const CHART_WIDTH = 520
const CHART_HEIGHT = 190
const PLOT_LEFT = 8
const PLOT_RIGHT = 8
const PLOT_TOP = 16
const PLOT_BOTTOM = 16
const INNER_WIDTH = CHART_WIDTH - PLOT_LEFT - PLOT_RIGHT
const INNER_HEIGHT = CHART_HEIGHT - PLOT_TOP - PLOT_BOTTOM

const orderedHistory = computed(() => props.history
  .map(presentMacroPoint)
  .sort((a, b) => a.date.localeCompare(b.date)))
const displayPoint = computed(() => props.point ? presentMacroPoint(props.point) : null)

const scale = computed(() => {
  const values = orderedHistory.value.map((point) => point.value)
  if (!values.length) {
    return {min: 0, max: 1}
  }
  const min = Math.min(...values)
  const max = Math.max(...values)
  const padding = Math.max(0.1, (max - min) * 0.16)
  return {min: min - padding, max: max + padding}
})

const plotPoints = computed(() => {
  const span = Math.max(0.1, scale.value.max - scale.value.min)
  const step = orderedHistory.value.length > 1
    ? INNER_WIDTH / (orderedHistory.value.length - 1)
    : 0
  return orderedHistory.value.map((point, index) => ({
    x: PLOT_LEFT + step * index,
    y: PLOT_TOP + ((scale.value.max - point.value) / span) * INNER_HEIGHT,
    point,
  }))
})

const linePoints = computed(() => plotPoints.value.map((point) => `${point.x},${point.y}`).join(' '))
const lastPlotPoint = computed(() => plotPoints.value[plotPoints.value.length - 1] ?? null)

const change = computed(() => {
  const points = orderedHistory.value
  if (points.length < 2) {
    return null
  }
  return points[points.length - 1].value - points[points.length - 2].value
})

const changeClass = computed(() => {
  if (change.value == null || change.value === 0) {
    return 'text-muted-foreground'
  }
  return change.value > 0 ? 'text-[var(--trend-up)]' : 'text-[var(--trend-down)]'
})
</script>

<template>
  <section class="min-w-0 border border-border/60">
    <div class="border-b border-border/60 px-4 py-4">
      <h2 class="font-display text-base font-semibold text-foreground">{{ t('macro.history') }}</h2>
      <p class="mt-1 truncate text-xs text-muted-foreground">
        {{ t(`macro.indicators.${props.indicator}`) }}
      </p>
    </div>

    <div v-if="props.loading" class="flex min-h-72 items-center justify-center text-sm text-muted-foreground">
      {{ t('common.loading') }}
    </div>
    <div v-else-if="!displayPoint" class="flex min-h-72 items-center justify-center px-6 text-center text-sm text-muted-foreground">
      {{ t('macro.historyUnavailable') }}
    </div>
    <div v-else-if="!orderedHistory.length" class="flex min-h-72 items-center justify-center px-6 text-center text-sm text-muted-foreground">
      {{ t('macro.historyEmpty') }}
    </div>
    <div v-else class="p-4">
      <svg
        class="h-52 w-full"
        :viewBox="`0 0 ${CHART_WIDTH} ${CHART_HEIGHT}`"
        role="img"
        :aria-label="t('macro.history')"
      >
        <line
          :x1="PLOT_LEFT"
          :x2="CHART_WIDTH - PLOT_RIGHT"
          :y1="CHART_HEIGHT / 2"
          :y2="CHART_HEIGHT / 2"
          class="text-border"
          stroke="currentColor"
          stroke-dasharray="2 5"
        />
        <polyline
          :points="linePoints"
          fill="none"
          class="text-primary"
          stroke="currentColor"
          stroke-linecap="round"
          stroke-linejoin="round"
          stroke-width="3"
        />
        <circle
          v-if="lastPlotPoint"
          :cx="lastPlotPoint.x"
          :cy="lastPlotPoint.y"
          r="5"
          fill="var(--card)"
          class="text-primary"
          stroke="currentColor"
          stroke-width="3"
        />
      </svg>

      <div class="mt-2 flex items-end justify-between gap-4">
        <div>
          <div class="text-[11px] text-muted-foreground">{{ t('macro.latestValue') }}</div>
          <div class="mt-1 text-xl font-semibold tabular-nums text-foreground">
            {{ formatNumber(displayPoint.value, 2) }}
            <span v-if="displayPoint.unit" class="text-xs font-normal text-muted-foreground">{{ displayPoint.unit }}</span>
          </div>
        </div>
        <Badge v-if="change != null" variant="outline" :class="changeClass">
          {{ change > 0 ? '+' : '' }}{{ formatNumber(change, 2) }}
        </Badge>
      </div>
      <div class="mt-3 flex justify-between text-[11px] tabular-nums text-muted-foreground">
        <span>{{ orderedHistory[0].date }}</span>
        <span>{{ orderedHistory[orderedHistory.length - 1].date }}</span>
      </div>
    </div>
  </section>
</template>
