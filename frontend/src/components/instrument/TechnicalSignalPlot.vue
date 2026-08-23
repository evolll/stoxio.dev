<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import type { CSSProperties } from "vue";
import type { TechnicalAnalysis } from "@/lib/types";
import { formatNumber } from "@/lib/format";
import MetricHelpLabel from "@/components/metrics/MetricHelpLabel.vue";

interface SignalMarker {
    label: string;
    value: number;
    position: number;
}

interface OscillatorGroup {
    key: string;
    label: string;
    description: string;
    markers: SignalMarker[];
}

interface MacdRow {
    key: string;
    label: string;
    value: number;
}

const props = defineProps<{
    analysis: TechnicalAnalysis;
    currentPrice?: number | null;
}>();

const { t } = useI18n();

const oscillatorGroups = computed<OscillatorGroup[]>(() => {
    const groups: OscillatorGroup[] = [];
    const rsiMarkers = Object.entries(props.analysis.rsi).map(([period, value]) => ({
        label: `RSI${period}`,
        value,
        position: clamp(value, 0, 100),
    }));
    if (rsiMarkers.length > 0) {
        groups.push({
            key: "rsi",
            label: "RSI",
            description: t("analytics.technicalDescriptions.rsi"),
            markers: rsiMarkers,
        });
    }
    if (props.analysis.kdj != null) {
        groups.push({
            key: "kdj",
            label: "KDJ",
            description: t("analytics.technicalDescriptions.kdj"),
            markers: [
                marker("K", props.analysis.kdj.k),
                marker("D", props.analysis.kdj.d),
                marker("J", props.analysis.kdj.j),
            ],
        });
    }
    return groups;
});

const macdRows = computed<MacdRow[]>(() => {
    const macd = props.analysis.macd;
    if (macd == null) {
        return [];
    }
    return [
        { key: "line", label: t("instrument.macdLine"), value: macd.line.amount },
        { key: "signal", label: t("instrument.macdSignal"), value: macd.signal.amount },
        { key: "histogram", label: t("instrument.macdHistogram"), value: macd.histogram.amount },
    ];
});

const macdScale = computed(() => {
    return Math.max(...macdRows.value.map((row) => Math.abs(row.value)), 0.000001);
});

const bollingerPosition = computed(() => {
    const bands = props.analysis.bollingerBands;
    const currentPrice = props.currentPrice;
    if (bands == null || currentPrice == null || bands.upper.amount <= bands.lower.amount) {
        return null;
    }
    const range = bands.upper.amount - bands.lower.amount;
    return {
        current: clamp(((currentPrice - bands.lower.amount) / range) * 100, 0, 100),
        middle: clamp(((bands.middle.amount - bands.lower.amount) / range) * 100, 0, 100),
        lower: bands.lower.amount,
        middleValue: bands.middle.amount,
        upper: bands.upper.amount,
        currentValue: currentPrice,
    };
});

function marker(label: string, value: number): SignalMarker {
    return { label, value, position: clamp(value, 0, 100) };
}

function clamp(value: number, minimum: number, maximum: number): number {
    return Math.min(Math.max(value, minimum), maximum);
}

function markerStyle(markerValue: SignalMarker, index: number): CSSProperties {
    return {
        left: `${markerValue.position}%`,
        backgroundColor: markerColor(index),
    };
}

function markerColor(index: number): string {
    return ["var(--primary)", "var(--foreground)", "var(--muted-foreground)"][index % 3];
}

function macdBarStyle(value: number): CSSProperties {
    const width = Math.max((Math.abs(value) / macdScale.value) * 50, 1);
    return value >= 0 ? { left: "50%", width: `${width}%` } : { right: "50%", width: `${width}%` };
}
</script>

<template>
  <div class="grid gap-x-8 gap-y-5 sm:grid-cols-2">
    <section v-for="group in oscillatorGroups" :key="group.key">
      <div class="text-xs font-medium text-muted-foreground">
        <MetricHelpLabel :label="group.label" :description="group.description" />
      </div>
      <div class="relative mt-3">
        <div class="flex h-2 overflow-hidden rounded-sm">
          <span class="w-[30%] bg-muted/70" />
          <span class="w-[40%] border-x border-border/60 bg-muted/35" />
          <span class="w-[30%] bg-muted/70" />
        </div>
        <span
          v-for="(signalMarker, index) in group.markers"
          :key="signalMarker.label"
          class="absolute top-1 size-2.5 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-background"
          :style="markerStyle(signalMarker, index)"
        />
      </div>
      <div class="mt-2 flex flex-wrap gap-x-3 gap-y-1">
        <span
          v-for="(signalMarker, index) in group.markers"
          :key="`${signalMarker.label}-legend`"
          class="inline-flex items-center gap-1.5 text-xs tabular-nums text-muted-foreground"
        >
          <span class="size-1.5 rounded-full" :style="{ backgroundColor: markerColor(index) }" />
          {{ signalMarker.label }} {{ formatNumber(signalMarker.value, 2) }}
        </span>
      </div>
    </section>

    <section v-if="macdRows.length">
      <div class="text-xs font-medium text-muted-foreground">
        <MetricHelpLabel label="MACD" :description="t('analytics.technicalDescriptions.macd')" />
      </div>
      <div class="mt-2.5 space-y-2">
        <div
          v-for="row in macdRows"
          :key="row.key"
          class="grid grid-cols-[4.5rem_minmax(0,1fr)_4.5rem] items-center gap-2"
        >
          <span class="truncate text-xs text-muted-foreground">{{ row.label }}</span>
          <div class="relative h-2 bg-muted/45">
            <span class="absolute inset-y-[-2px] left-1/2 w-px bg-border" />
            <span
              class="absolute inset-y-0"
              :class="row.value >= 0 ? 'bg-[var(--trend-up)]' : 'bg-[var(--trend-down)]'"
              :style="macdBarStyle(row.value)"
            />
          </div>
          <span class="text-right text-xs tabular-nums text-foreground">{{ formatNumber(row.value, 4) }}</span>
        </div>
      </div>
    </section>

    <section v-if="bollingerPosition">
      <div class="text-xs font-medium text-muted-foreground">
        <MetricHelpLabel
          :label="t('instrument.bollingerBands')"
          :description="t('analytics.technicalDescriptions.bollinger')"
        />
      </div>
      <div class="relative mt-3 h-2 bg-muted/50">
        <span
          class="absolute inset-y-[-3px] w-px bg-muted-foreground"
          :style="{ left: `${bollingerPosition.middle}%` }"
        />
        <span
          class="absolute top-1 size-3 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-background bg-primary"
          :style="{ left: `${bollingerPosition.current}%` }"
        />
      </div>
      <div class="mt-2 grid grid-cols-3 gap-2 text-xs tabular-nums text-muted-foreground">
        <span>{{ formatNumber(bollingerPosition.lower, 2) }}</span>
        <span class="text-center">{{ formatNumber(bollingerPosition.middleValue, 2) }}</span>
        <span class="text-right">{{ formatNumber(bollingerPosition.upper, 2) }}</span>
      </div>
      <div class="mt-1 text-xs tabular-nums text-foreground">
        {{ t("analytics.currentPrice") }} {{ formatNumber(bollingerPosition.currentValue, 2) }}
      </div>
    </section>
  </div>
</template>
