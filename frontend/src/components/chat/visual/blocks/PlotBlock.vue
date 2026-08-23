<script setup lang="ts">
import { computed } from "vue";
import type { VisualPlotNode } from "@/lib/visuals/types";
import D3PlotCanvas from "../plots/D3PlotCanvas.vue";
import VisualFallbackBlock from "./VisualFallbackBlock.vue";

const props = defineProps<{
    node: VisualPlotNode;
}>();

const validLayerCount = computed(() => props.node.layers.filter((layer) => !("fallback" in layer)).length);
const fallbackLayers = computed(() =>
    validLayerCount.value === 0 ? [] : props.node.layers.filter((layer) => "fallback" in layer),
);
</script>

<template>
  <section class="min-w-0">
    <div v-if="node.label" class="flex items-baseline gap-4">
      <h3 class="m-0 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    </div>
    <D3PlotCanvas :node="node" />
    <VisualFallbackBlock
      v-for="(layer, index) in fallbackLayers"
      :key="index"
      :node="{ type: 'fallback', ...(layer.label ? { title: layer.label } : {}) }"
      class="mt-3"
    />
  </section>
</template>
