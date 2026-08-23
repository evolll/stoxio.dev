<script setup lang="ts">
import { computed, shallowRef, useTemplateRef, watchEffect } from "vue";
import { useResizeObserver } from "@vueuse/core";
import { useI18n } from "vue-i18n";
import { PLOT_WIDTH } from "@/lib/visuals/geometry/shared";
import { clearPlot, renderPlot } from "@/lib/visuals/renderers/plotRenderer";
import type { VisualPlotNode } from "@/lib/visuals/types";

const props = defineProps<{
    node: VisualPlotNode;
}>();

const { locale, t } = useI18n();
const plotHost = useTemplateRef<HTMLElement>("plotHost");
const plotWidth = shallowRef(PLOT_WIDTH);
const readout = shallowRef<string | null>(null);
const ariaLabel = computed(() => props.node.label ?? t("chat.visualNoData"));

useResizeObserver(plotHost, (entries) => {
    const width = entries[0]?.contentRect.width;
    if (width && width > 0) {
        plotWidth.value = Math.max(300, Math.round(width));
    }
});

watchEffect((onCleanup) => {
    const container = plotHost.value;
    if (!container) {
        return;
    }
    renderPlot({
        container,
        node: props.node,
        width: plotWidth.value,
        locale: locale.value,
        ariaLabel: ariaLabel.value,
        unavailableLabel: t("chat.visualUnavailable"),
        onReadout: (value) => {
            readout.value = value;
        },
    });
    onCleanup(() => {
        clearPlot(container);
        readout.value = null;
    });
});
</script>

<template>
  <div class="relative min-w-0 pt-1">
    <div
      v-if="readout"
      data-visual-readout
      class="pointer-events-none absolute top-2 right-2 z-10 max-w-[calc(100%-1rem)] rounded-md bg-popover/95 px-2.5 py-1.5 text-xs font-medium text-foreground tabular-nums"
      aria-live="polite"
    >
      {{ readout }}
    </div>
    <div ref="plotHost" class="min-w-0" />
  </div>
</template>
