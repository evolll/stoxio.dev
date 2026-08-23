<script setup lang="ts">
// Interactive price chart built on lightweight-charts (TradingView's open-source
// engine — the de-facto standard for financial charts). Renders a close-price
// series (area/line by default, candlestick on demand) plus an optional volume
// histogram, with Daily/Weekly/Monthly period and 1M/3M/6M/1Y/10Y range
// selectors.
//
// Two modes (unchanged from the previous unovis implementation):
//  - Self-loading: pass `instrumentId` and the chart fetches candles itself when the
//    period or range changes.
//  - Controlled: pass `candles` directly (legacy callers) — range selector is
//    hidden; the period selector shows only when `showPeriod` is set and emits
//    `periodChange`.
//
// Theming: chart colors/grid/text read the live shadcn/tailwind CSS variables
// (--primary, --border, --muted-foreground, --card, --foreground, --trend-*) so
// light/dark and the red-up/green-up trend preference all stay in sync. A
// MutationObserver re-applies the palette when the theme toggles. A
// ResizeObserver keeps the chart matched to its container width, and the chart
// instance is remove()-d on unmount to avoid leaks.
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import {
    type AreaData,
    AreaSeries,
    type CandlestickData,
    CandlestickSeries,
    ColorType,
    createChart,
    CrosshairMode,
    type HistogramData,
    HistogramSeries,
    type IChartApi,
    type ISeriesApi,
    LineStyle,
    type Time,
} from "lightweight-charts";
import { marketApi } from "@/lib/services";
import type { Candle, CandlePeriod } from "@/lib/types";
import { dateRangeEndingTodayByMonths, dateRangeEndingTodayByYears, type DateRange } from "@/lib/dateRanges";
import { Card } from "@/components/ui/card";

const props = withDefaults(
    defineProps<{
        /** When set, the chart self-loads candles from market.service. */
        instrumentId?: string;
        /** Controlled candle data (used when `instrumentId` is not provided). */
        candles?: readonly Candle[];
        height?: number;
        showPeriod?: boolean;
        showRange?: boolean;
        compact?: boolean;
        /**
         * Drop the surrounding Card surface and render just the controls + chart. Used when an outer
         * component (e.g. a chat ChartCard) already provides the card, so the chart does not become a
         * card-inside-a-card with doubled borders and padding.
         */
        bare?: boolean;
    }>(),
    {
        instrumentId: undefined,
        candles: () => [],
        height: 220,
        showPeriod: false,
        showRange: false,
        compact: false,
        bare: false,
    },
);

const emit = defineEmits<{
    periodChange: [period: CandlePeriod];
    rangeChange: [range: string];
}>();

const { t } = useI18n();

// ── Period (candle aggregation) ──
const PERIODS: { key: CandlePeriod; labelKey: string }[] = [
    { key: "DAILY", labelKey: "chart.periodDaily" },
    { key: "WEEKLY", labelKey: "chart.periodWeekly" },
    { key: "MONTHLY", labelKey: "chart.periodMonthly" },
];
const activePeriod = ref<CandlePeriod>("DAILY");

// ── Range (time window) ──
const RANGES: { key: string; labelKey: string; months: number }[] = [
    { key: "1M", labelKey: "chart.range1M", months: 1 },
    { key: "3M", labelKey: "chart.range3M", months: 3 },
    { key: "6M", labelKey: "chart.range6M", months: 6 },
    { key: "1Y", labelKey: "chart.range1Y", months: 12 },
    { key: "10Y", labelKey: "chart.range10Y", months: 120 },
];
const activeRange = ref("3M");

// ── Chart type (line vs candlestick) ──
type ChartType = "line" | "candles";
const CHART_TYPES: { key: ChartType; labelKey: string }[] = [
    { key: "line", labelKey: "chart.typeLine" },
    { key: "candles", labelKey: "chart.typeCandle" },
];
const activeType = ref<ChartType>("line");

const ZOOM_IN_FACTOR = 0.75;
const ZOOM_OUT_FACTOR = 1 / ZOOM_IN_FACTOR;
const MIN_VISIBLE_BARS = 6;

// ── Self-loaded data ──
const loadedCandles = ref<Candle[]>([]);
const loading = ref(false);

// In self-loading mode use the fetched series, otherwise the controlled prop.
const candles = computed<readonly Candle[]>(() => (props.instrumentId ? loadedCandles.value : (props.candles ?? [])));

const hasData = computed(() => candles.value.length > 0);

// Trend color: green/red depending on first→last close (respects user trend pref).
const up = computed(() => {
    const data = candles.value;
    if (data.length < 2) {
        return true;
    }
    return data[data.length - 1].close >= data[0].close;
});

function rangeDates(months: number): DateRange {
    if (months >= 120) {
        return dateRangeEndingTodayByYears(10);
    }
    return dateRangeEndingTodayByMonths(months);
}

async function reload() {
    if (!props.instrumentId) {
        return;
    }
    loading.value = true;
    try {
        const range = RANGES.find((r) => r.key === activeRange.value);
        const { start, end } = rangeDates(range?.months ?? 3);
        loadedCandles.value =
            (await marketApi.candles(props.instrumentId, {
                period: activePeriod.value,
                start,
                end,
            })) ?? [];
    } catch {
        loadedCandles.value = [];
    } finally {
        loading.value = false;
    }
}

function selectPeriod(p: CandlePeriod) {
    if (activePeriod.value === p) {
        return;
    }
    activePeriod.value = p;
    emit("periodChange", p);
    reload();
}

function selectRange(r: string) {
    if (activeRange.value === r) {
        return;
    }
    activeRange.value = r;
    emit("rangeChange", r);
    reload();
}

function selectType(tp: ChartType) {
    if (activeType.value === tp) {
        return;
    }
    activeType.value = tp;
    rebuildSeries();
}

watch(() => props.instrumentId, reload);

// Show controls when self-loading, or when a legacy caller opts in.
const showControls = computed(() => (!!props.instrumentId || props.showPeriod) && !props.compact);
// Range + chart-type controls only make sense in the richer self-loading mode.
const showRich = computed(() => (!!props.instrumentId || props.showRange) && !props.compact);

// ── lightweight-charts wiring ──
const chartEl = ref<HTMLDivElement | null>(null);
const chart = shallowRef<IChartApi | null>(null);
const priceSeries = shallowRef<ISeriesApi<"Area" | "Line" | "Candlestick"> | null>(null);
const volumeSeries = shallowRef<ISeriesApi<"Histogram"> | null>(null);
let resizeObserver: ResizeObserver | null = null;
let themeObserver: MutationObserver | null = null;

/** Resolve a CSS variable to a concrete color string against the chart element. */
function cssVar(name: string, fallback = "#888"): string {
    const el = chartEl.value ?? document.documentElement;
    const v = getComputedStyle(el).getPropertyValue(name).trim();
    return v || fallback;
}

interface Palette {
    text: string;
    grid: string;
    border: string;
    background: string;
    trendUp: string;
    trendDown: string;
    line: string;
    volumeUp: string;
    volumeDown: string;
}

function readPalette(): Palette {
    const trendUp = cssVar("--trend-up", "#16a34a");
    const trendDown = cssVar("--trend-down", "#dc2626");
    const line = up.value ? trendUp : trendDown;
    return {
        text: cssVar("--muted-foreground", "#888"),
        grid: cssVar("--border", "rgba(128,128,128,0.15)"),
        border: cssVar("--border", "rgba(128,128,128,0.15)"),
        // `transparent` lets the surrounding Card supply the surface color.
        background: "transparent",
        trendUp,
        trendDown,
        line,
        volumeUp: trendUp,
        volumeDown: trendDown,
    };
}

/** Translucent helper for area gradient fills / volume bars. */
function withAlpha(color: string, alpha: number): string {
    // Hex (#rgb / #rrggbb) → rgba(); otherwise wrap via color-mix as a fallback.
    const hex = color.replace("#", "");
    if (/^[0-9a-fA-F]{6}$/.test(hex)) {
        const r = parseInt(hex.slice(0, 2), 16);
        const g = parseInt(hex.slice(2, 4), 16);
        const b = parseInt(hex.slice(4, 6), 16);
        return `rgba(${r}, ${g}, ${b}, ${alpha})`;
    }
    if (/^[0-9a-fA-F]{3}$/.test(hex)) {
        const r = parseInt(hex[0] + hex[0], 16);
        const g = parseInt(hex[1] + hex[1], 16);
        const b = parseInt(hex[2] + hex[2], 16);
        return `rgba(${r}, ${g}, ${b}, ${alpha})`;
    }
    return `color-mix(in srgb, ${color} ${Math.round(alpha * 100)}%, transparent)`;
}

function applyTheme() {
    const c = chart.value;
    if (!c) {
        return;
    }
    const p = readPalette();
    c.applyOptions({
        layout: {
            background: { type: ColorType.Solid, color: p.background },
            textColor: p.text,
            fontFamily: cssVar("--font-mono", "monospace"),
            attributionLogo: false,
        },
        grid: {
            vertLines: { visible: false },
            horzLines: { color: p.grid, style: LineStyle.Solid },
        },
        rightPriceScale: { borderColor: p.border, visible: !props.compact },
        timeScale: { borderColor: p.border, visible: !props.compact },
        crosshair: {
            mode: CrosshairMode.Normal,
            vertLine: { color: p.text, width: 1, style: LineStyle.Dashed, labelBackgroundColor: p.line },
            horzLine: { color: p.text, width: 1, style: LineStyle.Dashed, labelBackgroundColor: p.line },
        },
    });
    styleSeries(p);
}

/** Apply colors to whatever price series is currently mounted. */
function styleSeries(p: Palette) {
    const s = priceSeries.value;
    if (s) {
        if (activeType.value === "candles") {
            s.applyOptions({
                upColor: p.trendUp,
                downColor: p.trendDown,
                borderUpColor: p.trendUp,
                borderDownColor: p.trendDown,
                wickUpColor: p.trendUp,
                wickDownColor: p.trendDown,
            });
        } else {
            s.applyOptions({
                lineColor: p.line,
                topColor: withAlpha(p.line, 0.28),
                bottomColor: withAlpha(p.line, 0.02),
                lineWidth: 2,
            });
        }
    }
    const v = volumeSeries.value;
    if (v) {
        v.applyOptions({ color: withAlpha(p.line, 0.4) });
    }
}

/** Map a Candle[] into the series-specific data shapes. lightweight-charts
 *  accepts ISO 'YYYY-MM-DD' strings directly as the daily time axis. */
function dedup(data: readonly Candle[]): Candle[] {
    const sorted = [...data].sort((a, b) => a.date.localeCompare(b.date));
    const seen = new Set<string>();
    return sorted.filter((c) => {
        if (seen.has(c.date)) {
            return false;
        }
        seen.add(c.date);
        return true;
    });
}

function toAreaData(data: readonly Candle[]): AreaData<Time>[] {
    return dedup(data).map((c) => ({ time: c.date as Time, value: c.close }));
}
function toCandleData(data: readonly Candle[]): CandlestickData<Time>[] {
    return dedup(data).map((c) => ({
        time: c.date as Time,
        open: c.open,
        high: c.high,
        low: c.low,
        close: c.close,
    }));
}
function toVolumeData(data: readonly Candle[], p: Palette): HistogramData<Time>[] {
    let prevClose: number | null = null;
    return dedup(data).map((c) => {
        const rising = prevClose == null ? c.close >= c.open : c.close >= prevClose;
        prevClose = c.close;
        return {
            time: c.date as Time,
            value: c.volume,
            color: withAlpha(rising ? p.volumeUp : p.volumeDown, 0.35),
        };
    });
}

/** (Re)create the price + volume series for the current chart type, then feed data. */
function rebuildSeries() {
    const c = chart.value;
    if (!c) {
        return;
    }
    // Drop existing series before adding new ones.
    if (priceSeries.value) {
        c.removeSeries(priceSeries.value);
        priceSeries.value = null;
    }
    if (volumeSeries.value) {
        c.removeSeries(volumeSeries.value);
        volumeSeries.value = null;
    }

    const p = readPalette();

    if (activeType.value === "candles") {
        priceSeries.value = c.addSeries(CandlestickSeries, {
            priceLineVisible: false,
            lastValueVisible: !props.compact,
        }) as ISeriesApi<"Candlestick">;
    } else {
        priceSeries.value = c.addSeries(AreaSeries, {
            priceLineVisible: false,
            lastValueVisible: !props.compact,
            lineType: 0,
        }) as ISeriesApi<"Area">;
    }
    // Leave room at the bottom for the volume overlay (unless compact).
    priceSeries.value.priceScale().applyOptions({
        scaleMargins: { top: 0.08, bottom: props.compact ? 0.08 : 0.26 },
    });

    // Volume histogram on its own overlay scale pinned to the bottom.
    if (!props.compact) {
        volumeSeries.value = c.addSeries(HistogramSeries, {
            priceFormat: { type: "volume" },
            priceScaleId: "vol",
            priceLineVisible: false,
            lastValueVisible: false,
        }) as ISeriesApi<"Histogram">;
        c.priceScale("vol").applyOptions({ scaleMargins: { top: 0.82, bottom: 0 } });
    }

    feedData(p);
    styleSeries(p);
}

/** Push the current candle set into the mounted series. */
function feedData(p = readPalette()) {
    if (!priceSeries.value) {
        return;
    }
    const data = candles.value;
    if (activeType.value === "candles") {
        (priceSeries.value as ISeriesApi<"Candlestick">).setData(toCandleData(data));
    } else {
        (priceSeries.value as ISeriesApi<"Area">).setData(toAreaData(data));
    }
    if (volumeSeries.value) {
        volumeSeries.value.setData(toVolumeData(data, p));
    }
    chart.value?.timeScale().fitContent();
}

function zoomBy(factor: number) {
    const timeScale = chart.value?.timeScale();
    const visibleRange = timeScale?.getVisibleLogicalRange();
    const dataLength = dedup(candles.value).length;

    if (!timeScale || !visibleRange || dataLength < 2) {
        return;
    }

    const currentBars = Math.max(1, visibleRange.to - visibleRange.from);
    const minimumBars = Math.min(MIN_VISIBLE_BARS, dataLength);
    const maximumBars = dataLength;
    const nextBars = Math.min(maximumBars, Math.max(minimumBars, currentBars * factor));
    const center = (visibleRange.from + visibleRange.to) / 2;
    const maxFrom = Math.max(0, dataLength - nextBars);
    const from = Math.min(maxFrom, Math.max(0, center - nextBars / 2));

    timeScale.setVisibleLogicalRange({
        from,
        to: Math.min(dataLength, from + nextBars),
    });
}

function zoomIn() {
    zoomBy(ZOOM_IN_FACTOR);
}

function zoomOut() {
    zoomBy(ZOOM_OUT_FACTOR);
}

function resetZoom() {
    chart.value?.timeScale().fitContent();
}

defineExpose({ zoomIn, zoomOut, resetZoom });

function createChartInstance() {
    if (!chartEl.value || chart.value) {
        return;
    }
    chart.value = createChart(chartEl.value, {
        height: props.height,
        autoSize: false,
        handleScale: !props.compact,
        handleScroll: !props.compact,
        layout: { attributionLogo: false },
        leftPriceScale: { visible: false },
        timeScale: {
            timeVisible: false,
            secondsVisible: false,
            visible: !props.compact,
            fixLeftEdge: true,
            fixRightEdge: true,
        },
        rightPriceScale: { visible: !props.compact },
    });
    applyTheme();
    rebuildSeries();

    // Match container width; height stays fixed via the `height` prop.
    resizeObserver = new ResizeObserver((entries) => {
        const w = entries[0]?.contentRect.width;
        if (w && chart.value) {
            chart.value.applyOptions({ width: Math.floor(w) });
        }
    });
    resizeObserver.observe(chartEl.value);

    // Re-theme when the app toggles light/dark or the trend preference changes.
    themeObserver = new MutationObserver(() => applyTheme());
    themeObserver.observe(document.documentElement, {
        attributes: true,
        attributeFilter: ["class", "data-trend"],
    });
}

function destroyChart() {
    resizeObserver?.disconnect();
    resizeObserver = null;
    themeObserver?.disconnect();
    themeObserver = null;
    priceSeries.value = null;
    volumeSeries.value = null;
    chart.value?.remove();
    chart.value = null;
}

onMounted(() => {
    if (hasData.value) {
        createChartInstance();
    }
    if (props.instrumentId) {
        reload();
    }
});

onBeforeUnmount(destroyChart);

// Height changes — apply live.
watch(
    () => props.height,
    (h) => chart.value?.applyOptions({ height: h }),
);

// Data changes: create the chart on first data, feed it afterwards, and refresh
// trend-derived colors (up/down flips the palette).
watch(
    candles,
    () => {
        if (!hasData.value) {
            destroyChart();
            return;
        }
        if (!chart.value) {
            createChartInstance();
        } else {
            const p = readPalette();
            feedData(p);
            styleSeries(p);
        }
    },
    { flush: "post" },
);
</script>

<template>
  <component :is="bare ? 'div' : Card" :class="bare ? 'flex flex-col gap-3' : 'gap-3 overflow-hidden px-4 py-4'">
    <!-- Period + range + type selectors -->
    <div v-if="showControls" class="flex flex-wrap items-center gap-x-4 gap-y-2">
      <!-- Period (Daily/Weekly/Monthly) -->
      <div class="flex items-center gap-1">
        <button
          v-for="p in PERIODS"
          :key="p.key"
          class="rounded-md px-2.5 py-1 text-sm font-medium transition-colors"
          :class="activePeriod === p.key ? 'bg-primary/10 text-primary' : 'text-muted-foreground hover:text-foreground'"
          @click="selectPeriod(p.key)"
        >
          {{ t(p.labelKey) }}
        </button>
      </div>

      <!-- Chart type (Line/Candlestick) — self-loading mode only -->
      <div v-if="showRich" class="flex items-center gap-1">
        <button
          v-for="ct in CHART_TYPES"
          :key="ct.key"
          class="rounded-md px-2.5 py-1 text-sm font-medium transition-colors"
          :class="activeType === ct.key ? 'bg-primary/10 text-primary' : 'text-muted-foreground hover:text-foreground'"
          @click="selectType(ct.key)"
        >
          {{ t(ct.labelKey) }}
        </button>
      </div>

      <!-- Range (1M/3M/6M/1Y/All) — only meaningful in self-loading mode -->
      <div v-if="showRich" class="ml-auto flex items-center gap-1">
        <button
          v-for="r in RANGES"
          :key="r.key"
          class="rounded-md px-2 py-1 text-sm font-medium transition-colors"
          :class="activeRange === r.key ? 'bg-primary/10 text-primary' : 'text-muted-foreground hover:text-foreground'"
          @click="selectRange(r.key)"
        >
          {{ t(r.labelKey) }}
        </button>
      </div>
    </div>

    <div class="relative w-full" :style="{ height: `${height}px` }">
      <!-- Loading overlay (self-loading mode) -->
      <div
        v-if="loading"
        class="absolute inset-0 z-10 flex items-center justify-center bg-card/40 text-xs text-muted-foreground"
      >
        {{ t("common.loading") }}
      </div>

      <!-- lightweight-charts mounts here -->
      <div v-show="hasData" ref="chartEl" class="h-full w-full" />

      <!-- Empty state -->
      <div v-if="!hasData && !loading" class="flex h-full items-center justify-center text-sm text-muted-foreground">
        {{ t("chart.noData") }}
      </div>
    </div>
  </component>
</template>
