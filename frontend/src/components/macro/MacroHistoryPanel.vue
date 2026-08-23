<script setup lang="ts">
import { computed, shallowRef, useTemplateRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import type { MacroDataPoint } from "@/lib/types";
import { formatNumber } from "@/lib/format";
import { presentMacroPeriod, presentMacroPoint, type MacroDisplayPoint, type MacroIndicatorKey } from "@/lib/macro";

const props = defineProps<{
    indicator: MacroIndicatorKey;
    point: MacroDataPoint | null;
    history: MacroDataPoint[];
    loading: boolean;
}>();

const { t } = useI18n();

const CHART_WIDTH = 520;
const CHART_HEIGHT = 190;
const PLOT_LEFT = 8;
const PLOT_RIGHT = 8;
const PLOT_TOP = 16;
const PLOT_BOTTOM = 16;
const INNER_WIDTH = CHART_WIDTH - PLOT_LEFT - PLOT_RIGHT;
const INNER_HEIGHT = CHART_HEIGHT - PLOT_TOP - PLOT_BOTTOM;

interface PlotPoint {
    x: number;
    y: number;
    point: MacroDisplayPoint;
}

const chartSvg = useTemplateRef<SVGSVGElement>("chartSvg");
const hoveredIndex = shallowRef<number | null>(null);
const selectedIndex = shallowRef<number | null>(null);

const orderedHistory = computed(() =>
    props.history.map(presentMacroPoint).sort((a, b) => a.date.localeCompare(b.date)),
);
const displayPoint = computed(() => (props.point ? presentMacroPoint(props.point) : null));

const scale = computed(() => {
    const values = orderedHistory.value.map((point) => point.value);
    if (!values.length) {
        return { min: 0, max: 1 };
    }
    const min = Math.min(...values);
    const max = Math.max(...values);
    const padding = Math.max(0.1, (max - min) * 0.16);
    return { min: min - padding, max: max + padding };
});

const plotPoints = computed<PlotPoint[]>(() => {
    const span = Math.max(0.1, scale.value.max - scale.value.min);
    const step = orderedHistory.value.length > 1 ? INNER_WIDTH / (orderedHistory.value.length - 1) : 0;
    return orderedHistory.value.map((point, index) => ({
        x: PLOT_LEFT + step * index,
        y: PLOT_TOP + ((scale.value.max - point.value) / span) * INNER_HEIGHT,
        point,
    }));
});

const linePoints = computed(() => plotPoints.value.map((point) => `${point.x},${point.y}`).join(" "));
const lastPlotPoint = computed(() => plotPoints.value[plotPoints.value.length - 1] ?? null);
const interactionPoint = computed(() => {
    const index = hoveredIndex.value ?? selectedIndex.value;
    return index == null ? null : (plotPoints.value[index] ?? null);
});
const focusPoint = computed(() => interactionPoint.value ?? lastPlotPoint.value);

watch([() => props.indicator, () => props.history], () => {
    hoveredIndex.value = null;
    selectedIndex.value = null;
});

const change = computed(() => {
    const points = orderedHistory.value;
    if (points.length < 2) {
        return null;
    }
    return points[points.length - 1].value - points[points.length - 2].value;
});

const changeClass = computed(() => {
    if (change.value == null || change.value === 0) {
        return "text-muted-foreground";
    }
    return change.value > 0 ? "text-[var(--trend-up)]" : "text-[var(--trend-down)]";
});

function activatePoint(index: number) {
    hoveredIndex.value = index;
}

function selectPoint(index: number) {
    selectedIndex.value = index;
    hoveredIndex.value = index;
}

function handlePointKeydown(event: KeyboardEvent, index: number) {
    let nextIndex: number | null = null;
    if (event.key === "ArrowLeft") {
        nextIndex = index - 1;
    } else if (event.key === "ArrowRight") {
        nextIndex = index + 1;
    } else if (event.key === "Home") {
        nextIndex = 0;
    } else if (event.key === "End") {
        nextIndex = plotPoints.value.length - 1;
    }
    if (nextIndex == null || !plotPoints.value.length) {
        return;
    }
    event.preventDefault();
    selectPoint(Math.min(Math.max(nextIndex, 0), plotPoints.value.length - 1));
}

function clearHover() {
    hoveredIndex.value = null;
}

function handlePointerMove(event: PointerEvent) {
    const svg = chartSvg.value;
    if (!svg || !plotPoints.value.length) {
        return;
    }
    const bounds = svg.getBoundingClientRect();
    if (bounds.width <= 0) {
        return;
    }
    const chartX = ((event.clientX - bounds.left) / bounds.width) * CHART_WIDTH;
    let nearestIndex = 0;
    let nearestDistance = Number.POSITIVE_INFINITY;
    plotPoints.value.forEach((point, index) => {
        const distance = Math.abs(point.x - chartX);
        if (distance < nearestDistance) {
            nearestDistance = distance;
            nearestIndex = index;
        }
    });
    activatePoint(nearestIndex);
}

function pointButtonStyle(point: PlotPoint): { left: string; top: string } {
    return {
        left: `${(point.x / CHART_WIDTH) * 100}%`,
        top: `${(point.y / CHART_HEIGHT) * 100}%`,
    };
}

function pointLabel(point: PlotPoint): string {
    return `${periodLabel(point.point)}: ${formatNumber(point.point.value, 2)}${point.point.unit ? ` ${point.point.unit}` : ""}`;
}

function periodLabel(point: MacroDataPoint): string {
    const period = presentMacroPeriod(point);
    return period ? t(period.translationKey, period.parameters) : (point.period ?? point.date);
}
</script>

<template>
  <section class="min-w-0 rounded-lg bg-muted/30 px-4 py-4 sm:px-5">
    <div class="flex items-start justify-between gap-3">
      <div>
        <h2 class="font-display text-base font-semibold text-foreground">{{ t("macro.history") }}</h2>
        <p class="mt-1 truncate text-xs text-muted-foreground">
          {{ t(`macro.indicators.${props.indicator}`) }}
        </p>
      </div>
      <span v-if="interactionPoint" class="shrink-0 text-xs tabular-nums text-muted-foreground">
        {{ periodLabel(interactionPoint.point) }}
      </span>
    </div>

    <div v-if="props.loading" class="flex min-h-72 items-center justify-center text-sm text-muted-foreground">
      {{ t("common.loading") }}
    </div>
    <div
      v-else-if="!displayPoint"
      class="flex min-h-72 items-center justify-center px-6 text-center text-sm text-muted-foreground"
    >
      {{ t("macro.historyUnavailable") }}
    </div>
    <div
      v-else-if="!orderedHistory.length"
      class="flex min-h-72 items-center justify-center px-6 text-center text-sm text-muted-foreground"
    >
      {{ t("macro.historyEmpty") }}
    </div>
    <div v-else class="mt-4">
      <div v-if="interactionPoint" class="mb-2 flex items-baseline justify-between gap-3 text-xs">
        <span class="text-muted-foreground">{{ periodLabel(interactionPoint.point) }}</span>
        <span class="font-mono font-semibold tabular-nums text-foreground">
          {{ formatNumber(interactionPoint.point.value, 2) }}
          <span v-if="interactionPoint.point.unit" class="ml-1 font-sans text-xs font-normal text-muted-foreground">
            {{ interactionPoint.point.unit }}
          </span>
        </span>
      </div>

      <div class="relative touch-none">
        <svg
          ref="chartSvg"
          class="h-52 w-full"
          :viewBox="`0 0 ${CHART_WIDTH} ${CHART_HEIGHT}`"
          role="img"
          :aria-label="t('macro.history')"
          @pointermove="handlePointerMove"
          @pointerleave="clearHover"
        >
          <line
            :x1="PLOT_LEFT"
            :x2="CHART_WIDTH - PLOT_RIGHT"
            :y1="CHART_HEIGHT / 2"
            :y2="CHART_HEIGHT / 2"
            class="text-border/70"
            stroke="currentColor"
            stroke-dasharray="2 5"
          />
          <template v-if="interactionPoint">
            <line
              :x1="interactionPoint.x"
              :x2="interactionPoint.x"
              :y1="PLOT_TOP"
              :y2="CHART_HEIGHT - PLOT_BOTTOM"
              class="text-primary/40"
              stroke="currentColor"
              stroke-dasharray="3 4"
            />
            <line
              :x1="PLOT_LEFT"
              :x2="CHART_WIDTH - PLOT_RIGHT"
              :y1="interactionPoint.y"
              :y2="interactionPoint.y"
              class="text-primary/40"
              stroke="currentColor"
              stroke-dasharray="3 4"
            />
          </template>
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
            v-if="focusPoint"
            :cx="focusPoint.x"
            :cy="focusPoint.y"
            r="5"
            fill="var(--muted)"
            class="text-primary"
            stroke="currentColor"
            stroke-width="3"
          />
        </svg>

        <button
          v-for="(point, index) in plotPoints"
          :key="`${point.point.date}-${index}`"
          type="button"
          class="macro-chart-point absolute size-6 -translate-x-1/2 -translate-y-1/2 rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
          :style="pointButtonStyle(point)"
          :aria-label="pointLabel(point)"
          @pointerenter="activatePoint(index)"
          @focus="activatePoint(index)"
          @blur="clearHover"
          @keydown="handlePointKeydown($event, index)"
          @click="selectPoint(index)"
        />
      </div>

      <div class="mt-3 flex items-end justify-between gap-4">
        <div>
          <div class="text-[11px] text-muted-foreground">{{ t("macro.latestValue") }}</div>
          <div class="mt-1 text-xl font-semibold tabular-nums text-foreground">
            {{ formatNumber(displayPoint.value, 2) }}
            <span v-if="displayPoint.unit" class="text-xs font-normal text-muted-foreground">{{
              displayPoint.unit
            }}</span>
          </div>
        </div>
        <span v-if="change != null" class="text-sm font-semibold tabular-nums" :class="changeClass">
          {{ change > 0 ? "+" : "" }}{{ formatNumber(change, 2) }}
        </span>
      </div>
      <div class="mt-2 flex justify-between text-[11px] tabular-nums text-muted-foreground">
        <span class="max-w-[48%] truncate" :title="periodLabel(orderedHistory[0])">
          {{ periodLabel(orderedHistory[0]) }}
        </span>
        <span class="max-w-[48%] truncate text-right" :title="periodLabel(orderedHistory[orderedHistory.length - 1])">
          {{ periodLabel(orderedHistory[orderedHistory.length - 1]) }}
        </span>
      </div>
    </div>
  </section>
</template>
