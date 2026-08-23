<script setup lang="ts">
import { useI18n } from "vue-i18n";

type TimelineTone = "default" | "positive" | "warning" | "danger" | "muted";

interface AxisMarker {
    key: string;
    label: string;
    value: string;
    caption?: string;
    tone: TimelineTone;
    position: number;
}

interface AxisSegment {
    key: string;
    label: string;
    value: string;
    caption: string;
    tone: TimelineTone;
    start: number;
    end: number;
}

defineProps<{
    markers: AxisMarker[];
    segments: AxisSegment[];
}>();

const { t } = useI18n();

function markerStyle(marker: AxisMarker): Record<string, string> {
    const position = clampPosition(marker.position);
    return {
        left: `${position}%`,
        transform: markerTransform(position),
    };
}

function markerTransform(position: number): string {
    if (position <= 5) {
        return "translateX(0)";
    }
    if (position >= 95) {
        return "translateX(-100%)";
    }
    return "translateX(-50%)";
}

function markerTextClass(position: number): string {
    if (position <= 5) {
        return "text-left";
    }
    if (position >= 95) {
        return "text-right";
    }
    return "text-center";
}

function markerAnchorClass(position: number): string {
    if (position <= 5) {
        return "items-start";
    }
    if (position >= 95) {
        return "items-end";
    }
    return "items-center";
}

function segmentStyle(segment: AxisSegment): Record<string, string> {
    const start = clampPosition(Math.min(segment.start, segment.end));
    const end = clampPosition(Math.max(segment.start, segment.end));
    const width = Math.max(end - start, 4);
    return {
        left: `${Math.min(start, 100 - width)}%`,
        width: `${width}%`,
    };
}

function clampPosition(position: number): number {
    return Math.max(0, Math.min(100, position));
}

function dotClass(tone: TimelineTone): string {
    if (tone === "positive") {
        return "bg-[var(--trend-up)]";
    }
    if (tone === "warning") {
        return "bg-amber-500";
    }
    if (tone === "danger") {
        return "bg-[var(--trend-down)]";
    }
    if (tone === "muted") {
        return "bg-muted-foreground/50";
    }
    return "bg-primary";
}

function segmentClass(tone: TimelineTone): string {
    if (tone === "positive") {
        return "bg-[var(--trend-up)]";
    }
    if (tone === "warning") {
        return "bg-amber-500";
    }
    if (tone === "danger") {
        return "bg-[var(--trend-down)]";
    }
    if (tone === "muted") {
        return "bg-muted-foreground/50";
    }
    return "bg-primary";
}
</script>

<template>
  <div v-if="markers.length || segments.length" class="space-y-3">
    <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">
      {{ t("instrument.profile.rulesAndFees") }}
    </div>
    <div v-if="markers.length" class="relative h-20 px-1">
      <div class="absolute left-1 right-1 top-10 h-px bg-border/80" />
      <div
        v-for="position in [0, 25, 50, 75, 100]"
        :key="position"
        class="absolute top-[2.125rem] h-3 w-px bg-border/80"
        :style="{ left: `${position}%` }"
      />
      <div
        v-for="marker in markers"
        :key="marker.key"
        class="absolute top-0 z-10 flex w-32 max-w-[38vw] flex-col"
        :class="markerAnchorClass(marker.position)"
        :style="markerStyle(marker)"
      >
        <div class="w-full" :class="markerTextClass(marker.position)">
          <div class="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">{{ marker.label }}</div>
          <div class="mt-0.5 line-clamp-1 text-sm font-medium leading-snug text-foreground">{{ marker.value }}</div>
          <div v-if="marker.caption" class="mt-0.5 line-clamp-1 text-xs leading-snug text-muted-foreground">
            {{ marker.caption }}
          </div>
        </div>
        <span class="mt-1 block size-2.5 rounded-full ring-4 ring-background" :class="dotClass(marker.tone)" />
      </div>
    </div>

    <div v-if="segments.length" class="space-y-2">
      <div
        v-for="segment in segments"
        :key="segment.key"
        class="grid gap-1 sm:grid-cols-[8rem_minmax(0,1fr)_5.5rem] sm:items-center sm:gap-3"
      >
        <div class="min-w-0 text-sm font-medium text-foreground">{{ segment.label }}</div>
        <div class="relative h-8 rounded-md bg-muted/30">
          <div class="absolute left-0 right-0 top-1/2 h-px -translate-y-1/2 bg-border/70" />
          <div
            class="absolute top-1/2 h-2 -translate-y-1/2 rounded-full"
            :class="segmentClass(segment.tone)"
            :style="segmentStyle(segment)"
          />
        </div>
        <div class="text-sm font-semibold tabular-nums text-foreground sm:text-right">{{ segment.value }}</div>
        <div class="text-xs leading-snug text-muted-foreground sm:col-start-2 sm:col-span-2">
          {{ segment.caption }}
        </div>
      </div>
    </div>
  </div>
</template>
