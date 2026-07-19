<script setup lang="ts">
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import type {MacroDataPoint} from '@/lib/types'
import {formatNumber} from '@/lib/format'
import {MACRO_YIELD_INDICATORS} from '@/lib/macro'

const props = defineProps<{
  points: MacroDataPoint[]
  loading: boolean
}>()

const {t} = useI18n()

const CHART_WIDTH = 720
const CHART_HEIGHT = 260
const PLOT_LEFT = 42
const PLOT_RIGHT = 20
const PLOT_TOP = 18
const PLOT_BOTTOM = 38
const INNER_WIDTH = CHART_WIDTH - PLOT_LEFT - PLOT_RIGHT
const INNER_HEIGHT = CHART_HEIGHT - PLOT_TOP - PLOT_BOTTOM

interface YieldPoint {
  key: string
  label: string
  value: number | null
  date: string | null
}

interface PlotPoint extends YieldPoint {
  x: number
  y: number | null
}

const pointByIndicator = computed(() =>
  new Map(props.points.map((point) => [point.indicator, point])),
)

const yields = computed<YieldPoint[]>(() =>
  MACRO_YIELD_INDICATORS.map((indicator) => {
    const point = pointByIndicator.value.get(indicator.key)
    return {
      key: indicator.key,
      label: t(`macro.indicators.${indicator.key}`),
      value: point?.value ?? null,
      date: point?.date ?? null,
    }
  }),
)

const scale = computed(() => {
  const values = yields.value
    .map((point) => point.value)
    .filter((value): value is number => value != null)
  if (!values.length) {
    return {min: 0, max: 1}
  }
  const min = Math.min(...values)
  const max = Math.max(...values)
  const padding = Math.max(0.1, (max - min) * 0.16)
  return {min: min - padding, max: max + padding}
})

const plotPoints = computed<PlotPoint[]>(() => {
  const span = Math.max(0.1, scale.value.max - scale.value.min)
  const step = yields.value.length > 1 ? INNER_WIDTH / (yields.value.length - 1) : 0
  return yields.value.map((point, index) => ({
    ...point,
    x: PLOT_LEFT + step * index,
    y: point.value == null
      ? null
      : PLOT_TOP + ((scale.value.max - point.value) / span) * INNER_HEIGHT,
  }))
})

const availablePoints = computed(() => plotPoints.value.filter((point) => point.y != null))

const segments = computed(() => plotPoints.value.slice(0, -1).flatMap((point, index) => {
  const next = plotPoints.value[index + 1]
  if (point.y == null || next?.y == null) {
    return []
  }
  return [{x1: point.x, y1: point.y, x2: next.x, y2: next.y}]
}))

const gridLines = computed(() => [0, 1, 2, 3].map((index) => {
  const ratio = index / 3
  return {
    y: PLOT_TOP + ratio * INNER_HEIGHT,
    value: scale.value.max - ratio * (scale.value.max - scale.value.min),
  }
}))

const latestDate = computed(() => {
  const dates = yields.value
    .map((point) => point.date)
    .filter((date): date is string => date != null)
  return dates.reduce((latest, date) => date > latest ? date : latest, '')
})

const hasCurve = computed(() => availablePoints.value.length > 0)
</script>

<template>
  <section class="border-y border-border/60 py-5">
    <div class="flex flex-wrap items-start justify-between gap-3 px-1">
      <div>
        <h2 class="font-display text-base font-semibold text-foreground">{{ t('macro.yieldCurve') }}</h2>
        <p class="mt-1 text-xs text-muted-foreground">{{ t('macro.yieldCurveSubtitle') }}</p>
      </div>
      <span v-if="latestDate" class="text-xs tabular-nums text-muted-foreground">
        {{ t('macro.latestDate', {date: latestDate}) }}
      </span>
    </div>

    <div v-if="props.loading" class="mt-5 flex h-64 items-center justify-center text-sm text-muted-foreground">
      {{ t('common.loading') }}
    </div>

    <div v-else-if="hasCurve" class="mt-4 overflow-x-auto">
      <svg
        class="h-64 min-w-[38rem] w-full"
        :viewBox="`0 0 ${CHART_WIDTH} ${CHART_HEIGHT}`"
        role="img"
        :aria-label="t('macro.yieldCurve')"
      >
        <g class="text-border">
          <line
            v-for="gridLine in gridLines"
            :key="gridLine.y"
            :x1="PLOT_LEFT"
            :x2="CHART_WIDTH - PLOT_RIGHT"
            :y1="gridLine.y"
            :y2="gridLine.y"
            stroke="currentColor"
            stroke-dasharray="2 5"
            stroke-width="1"
          />
        </g>
        <g class="fill-muted-foreground text-[10px]">
          <text
            v-for="gridLine in gridLines"
            :key="`label-${gridLine.y}`"
            :x="PLOT_LEFT - 8"
            :y="gridLine.y + 4"
            text-anchor="end"
            fill="currentColor"
          >
            {{ formatNumber(gridLine.value, 2) }}
          </text>
        </g>
        <g class="text-primary">
          <line
            v-for="segment in segments"
            :key="`${segment.x1}-${segment.x2}`"
            :x1="segment.x1"
            :x2="segment.x2"
            :y1="segment.y1"
            :y2="segment.y2"
            stroke="currentColor"
            stroke-linecap="round"
            stroke-width="3"
          />
          <circle
            v-for="point in availablePoints"
            :key="point.key"
            :cx="point.x"
            :cy="point.y ?? 0"
            r="5"
            fill="var(--card)"
            stroke="currentColor"
            stroke-width="3"
          >
            <title>{{ point.label }} {{ formatNumber(point.value, 2) }}</title>
          </circle>
        </g>
        <g class="fill-muted-foreground text-[10px]">
          <text
            v-for="point in plotPoints"
            :key="`tenor-${point.key}`"
            :x="point.x"
            :y="CHART_HEIGHT - 12"
            text-anchor="middle"
            fill="currentColor"
          >
            {{ point.label }}
          </text>
        </g>
      </svg>
    </div>

    <div v-else class="mt-5 flex h-64 items-center justify-center text-sm text-muted-foreground">
      {{ t('macro.noData') }}
    </div>

    <div class="mt-4 grid grid-cols-2 gap-x-5 gap-y-3 border-t border-border/50 pt-4 sm:grid-cols-4">
      <div v-for="point in yields" :key="point.key" class="min-w-0">
        <div class="truncate text-[11px] text-muted-foreground">{{ point.label }}</div>
        <div class="mt-1 text-sm font-semibold tabular-nums text-foreground">
          {{ formatNumber(point.value, 2) }}<span v-if="point.value != null" class="ml-1 text-xs font-normal text-muted-foreground">%</span>
        </div>
      </div>
    </div>
  </section>
</template>
