<script setup lang="ts">
// Minimal sparkline — tiny inline chart for list views.
// Shows the close-price trend as a thin line + subtle fill.
import { computed } from "vue";
import type { Candle } from "@/lib/types";

const props = withDefaults(
    defineProps<{
        candles: Candle[];
        width?: number;
        height?: number;
    }>(),
    { width: 64, height: 28 },
);

const points = computed(() => {
    const data = props.candles;
    if (!data.length) {
        return null;
    }
    const closes = data.map((c) => c.close);
    const min = Math.min(...closes);
    const max = Math.max(...closes);
    const range = max - min || 1;

    const w = props.width;
    const h = props.height;
    const pad = 2;

    const coords = closes.map((v, i) => ({
        x: pad + (closes.length === 1 ? (w - pad * 2) / 2 : (i / (closes.length - 1)) * (w - pad * 2)),
        y: pad + (h - pad * 2) - ((v - min) / range) * (h - pad * 2),
    }));

    const line = coords.map((p, i) => `${i === 0 ? "M" : "L"}${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(" ");
    const area = `${line} L${coords[coords.length - 1].x.toFixed(1)},${h - pad} L${coords[0].x.toFixed(1)},${h - pad} Z`;

    const up = closes[closes.length - 1] >= closes[0];
    return { line, area, up };
});

const color = computed(() => (points.value?.up ? "var(--trend-up)" : "var(--trend-down)"));
const gradId = computed(() => `spark-${Math.random().toString(36).slice(2, 8)}`);
</script>

<template>
  <svg
    v-if="points"
    :width="width"
    :height="height"
    :viewBox="`0 0 ${width} ${height}`"
    class="shrink-0"
    aria-hidden="true"
  >
    <defs>
      <linearGradient :id="gradId" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" :stop-color="color" stop-opacity="0.18" />
        <stop offset="100%" :stop-color="color" stop-opacity="0" />
      </linearGradient>
    </defs>
    <path :d="points.area" :fill="`url(#${gradId})`" />
    <path
      :d="points.line"
      fill="none"
      :stroke="color"
      stroke-width="1.5"
      stroke-linejoin="round"
      stroke-linecap="round"
      vector-effect="non-scaling-stroke"
    />
  </svg>
</template>
