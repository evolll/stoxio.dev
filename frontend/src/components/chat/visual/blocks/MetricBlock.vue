<script setup lang="ts">
import { computed } from "vue";
import type { VisualMetricNode } from "@/lib/visuals/types";

const props = defineProps<{
    node: VisualMetricNode;
}>();

const valueClass = computed(() => {
    if (props.node.emphasis === "strong" || props.node.tone === "primary") {
        return "text-primary";
    }
    if (props.node.tone === "info") {
        return "text-chart-2";
    }
    if (props.node.tone === "success") {
        return "text-chart-3";
    }
    if (props.node.tone === "warning") {
        return "text-chart-4";
    }
    if (props.node.tone === "danger") {
        return "text-destructive";
    }
    return "text-foreground";
});
</script>

<template>
  <section class="min-w-0 rounded-lg px-2 py-2.5 transition-colors hover:bg-muted/50 motion-reduce:transition-none">
    <span class="block text-xs leading-snug font-medium text-muted-foreground">{{ node.label }}</span>
    <div class="mt-1 flex flex-wrap items-baseline gap-1.5">
      <strong class="font-mono text-[1.35rem] leading-tight font-medium tabular-nums" :class="valueClass">{{
        node.value
      }}</strong>
      <span v-if="node.unit" class="text-[0.8rem] text-muted-foreground">{{ node.unit }}</span>
    </div>
    <p v-if="node.detail" class="mt-1 text-[0.8rem] leading-relaxed text-muted-foreground">{{ node.detail }}</p>
  </section>
</template>
