<script setup lang="ts">
// Normalized multi-instrument comparison: each series is rebased to 0% at the window start so
// instruments at very different price levels are visually comparable. Built directly on
// lightweight-charts (PriceChart is single-series) with the same CSS-variable theming approach.
import {computed, onBeforeUnmount, onMounted, ref, shallowRef, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {Loader2} from 'lucide-vue-next'
import {
    ColorType,
    createChart,
    type IChartApi,
    type ISeriesApi,
    type LineData,
    LineSeries,
    LineStyle,
    type Time,
} from 'lightweight-charts'
import {marketApi} from '@/lib/services'
import type {Candle, DirectiveSnapshot} from '@/lib/types'
import {splitInstrumentId} from '@/lib/instrument'
import {Card, CardContent} from '@/components/ui/card'

const props = defineProps<{
  instrumentIds: string[]
  period: string
  snapshot?: DirectiveSnapshot
}>()

const emit = defineEmits<{ open: [instrumentId: string] }>()

const { t } = useI18n()

// Distinct, theme-agnostic line colors. Capped at the palette length; extra ids are dropped.
const PALETTE = ['#2563eb', '#dc2626', '#16a34a', '#d97706', '#7c3aed', '#0891b2']

interface SeriesInfo {
  instrumentId: string
  code: string
  color: string
  changePercent: number | null
}

const legend = ref<SeriesInfo[]>([])
const loading = ref(true)
const hasData = computed(() => legend.value.length > 0)

const chartEl = ref<HTMLDivElement | null>(null)
const chart = shallowRef<IChartApi | null>(null)
const series = shallowRef<ISeriesApi<'Line'>[]>([])
let resizeObserver: ResizeObserver | null = null
let themeObserver: MutationObserver | null = null

function periodToLimit(period: string): number {
  switch ((period || '').toLowerCase()) {
    case '1w': case 'week': return 7
    case '1m': case 'month': return 30
    case '3m': return 90
    case '6m': return 180
    case '1y': case 'year': return 250
    default: return 90
  }
}

function cssVar(name: string, fallback: string): string {
  const el = chartEl.value ?? document.documentElement
  const v = getComputedStyle(el).getPropertyValue(name).trim()
  return v || fallback
}

/** Rebase a candle series to percentage change from its first close. */
function toNormalized(candles: Candle[]): LineData<Time>[] {
  const sorted = [...candles].sort((a, b) => a.date.localeCompare(b.date))
  const base = sorted.find((c) => c.close > 0)?.close
  if (!base) {
    return []
  }
  const seen = new Set<string>()
  const out: LineData<Time>[] = []
  for (const c of sorted) {
    if (seen.has(c.date)) {
      continue
    }
    seen.add(c.date)
    out.push({ time: c.date as Time, value: ((c.close - base) / base) * 100 })
  }
  return out
}

function applyTheme() {
  const c = chart.value
  if (!c) {
    return
  }
  c.applyOptions({
    layout: {
      background: { type: ColorType.Solid, color: 'transparent' },
      textColor: cssVar('--muted-foreground', '#888'),
      fontFamily: cssVar('--font-mono', 'monospace'),
      attributionLogo: false,
    },
    grid: {
      vertLines: { visible: false },
      horzLines: { color: cssVar('--border', 'rgba(128,128,128,0.15)'), style: LineStyle.Solid },
    },
    rightPriceScale: { borderColor: cssVar('--border', 'rgba(128,128,128,0.15)') },
    timeScale: { borderColor: cssVar('--border', 'rgba(128,128,128,0.15)') },
  })
}

async function load() {
  loading.value = true
  destroyChart()
  const snap = snapshotRecord(props.snapshot)
  if (snap) {
    const series = arrayOf<Record<string, unknown>>(snap.series)
    const ids = series.map((item) => typeof item.instrumentId === 'string' ? item.instrumentId : '')
      .filter((id) => id.length > 0)
      .slice(0, PALETTE.length)
    const candleSets = series.map((item) => arrayOf<Candle>(item.candles)).slice(0, PALETTE.length)
    buildChart(ids, candleSets)
    loading.value = false
    return
  }
  const limit = periodToLimit(props.period)
  const ids = props.instrumentIds.slice(0, PALETTE.length)
  try {
    const all = await Promise.all(
      ids.map((id) => marketApi.candles(id, limit).catch(() => [] as Candle[])),
    )
    buildChart(ids, all)
  } catch {
    legend.value = []
  } finally {
    loading.value = false
  }
}

function snapshotRecord(snapshot: DirectiveSnapshot | undefined): Record<string, unknown> | null {
  return isRecord(snapshot?.data) ? snapshot.data : null
}

function arrayOf<T>(value: unknown): T[] {
  return Array.isArray(value) ? value.filter(isRecord) as T[] : []
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

function buildChart(ids: string[], candleSets: Candle[][]) {
  const info: SeriesInfo[] = []
  const datasets: { color: string; data: LineData<Time>[] }[] = []
  ids.forEach((id, i) => {
    const normalized = toNormalized(candleSets[i] ?? [])
    if (normalized.length === 0) {
      return
    }
    const color = PALETTE[info.length % PALETTE.length]
    const last = normalized[normalized.length - 1].value as number
    info.push({
      instrumentId: id,
      code: splitInstrumentId(id).code,
      color,
      changePercent: last,
    })
    datasets.push({ color, data: normalized })
  })
  legend.value = info
  if (info.length === 0) {
    return
  }
  // Defer to next tick so the chart container is mounted (v-if flips with loading).
  requestAnimationFrame(() => mountChart(datasets))
}

function mountChart(datasets: { color: string; data: LineData<Time>[] }[]) {
  if (!chartEl.value || chart.value) {
    return
  }
  chart.value = createChart(chartEl.value, {
    height: 220,
    autoSize: false,
    layout: { attributionLogo: false },
    leftPriceScale: { visible: false },
    rightPriceScale: { visible: true },
    timeScale: { timeVisible: false, secondsVisible: false, fixLeftEdge: true, fixRightEdge: true },
  })
  applyTheme()
  series.value = datasets.map((d) =>
    chart.value!.addSeries(LineSeries, {
      color: d.color,
      lineWidth: 2,
      priceLineVisible: false,
      lastValueVisible: true,
      priceFormat: { type: 'percent' },
    }),
  )
  datasets.forEach((d, i) => series.value[i].setData(d.data))
  chart.value.timeScale().fitContent()

  resizeObserver = new ResizeObserver((entries) => {
    const w = entries[0]?.contentRect.width
    if (w && chart.value) {
      chart.value.applyOptions({ width: Math.floor(w) })
    }
  })
  resizeObserver.observe(chartEl.value)

  themeObserver = new MutationObserver(() => applyTheme())
  themeObserver.observe(document.documentElement, {
    attributes: true,
    attributeFilter: ['class', 'data-trend'],
  })
}

function destroyChart() {
  resizeObserver?.disconnect()
  resizeObserver = null
  themeObserver?.disconnect()
  themeObserver = null
  series.value = []
  chart.value?.remove()
  chart.value = null
}

onMounted(load)
watch(() => [props.instrumentIds, props.period, props.snapshot], load)
onBeforeUnmount(destroyChart)
</script>

<template>
  <Card class="overflow-hidden">
    <CardContent class="space-y-2 py-3">
      <div class="flex items-center gap-2 text-xs text-muted-foreground">
        {{ t('chat.compare') }}
      </div>
      <div v-if="loading" class="flex h-[220px] items-center justify-center">
        <Loader2 class="size-5 animate-spin text-muted-foreground" />
      </div>
      <template v-else-if="hasData">
        <!-- Legend: code + rebased change, clickable to open detail -->
        <div class="flex flex-wrap gap-x-4 gap-y-1">
          <button
            v-for="s in legend"
            :key="s.instrumentId"
            class="flex items-center gap-1.5 text-sm hover:underline"
            @click="emit('open', s.instrumentId)"
          >
            <span class="inline-block size-2.5 rounded-full" :style="{ backgroundColor: s.color }" />
            <span class="font-medium">{{ s.code }}</span>
            <span
              v-if="s.changePercent != null"
              class="tabular-nums"
              :class="s.changePercent >= 0 ? 'text-[var(--trend-up)]' : 'text-[var(--trend-down)]'"
            >
              {{ s.changePercent >= 0 ? '+' : '' }}{{ s.changePercent.toFixed(2) }}%
            </span>
          </button>
        </div>
        <div ref="chartEl" class="w-full" style="height: 220px" />
      </template>
      <div v-else class="flex h-[220px] items-center justify-center text-sm text-muted-foreground">
        {{ t('chart.noData') }}
      </div>
    </CardContent>
  </Card>
</template>
