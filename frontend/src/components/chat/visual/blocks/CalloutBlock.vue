<script setup lang="ts">
import { AlertCircle, CircleAlert, Info, Lightbulb, TriangleAlert } from "lucide-vue-next";
import { computed } from "vue";
import type { Component } from "vue";
import type { VisualCalloutNode, VisualTone } from "@/lib/visuals/types";

const props = defineProps<{
    node: VisualCalloutNode;
}>();

const icons: Record<VisualTone, Component> = {
    neutral: Info,
    primary: CircleAlert,
    info: Info,
    success: Lightbulb,
    warning: TriangleAlert,
    danger: AlertCircle,
};

const tones: Record<VisualTone, { surface: string; accent: string }> = {
    neutral: { surface: "bg-muted/55", accent: "text-muted-foreground" },
    primary: { surface: "bg-primary/8", accent: "text-primary" },
    info: { surface: "bg-chart-2/8", accent: "text-chart-2" },
    success: { surface: "bg-chart-3/8", accent: "text-chart-3" },
    warning: { surface: "bg-chart-4/8", accent: "text-chart-4" },
    danger: { surface: "bg-destructive/8", accent: "text-destructive" },
};

const icon = computed(() => icons[props.node.tone]);
const tone = computed(() => tones[props.node.tone]);
</script>

<template>
  <aside
    data-visual-callout
    class="grid grid-cols-[1.1rem_minmax(0,1fr)] gap-x-3 gap-y-0.5 rounded-lg px-3.5 py-3"
    :class="tone.surface"
  >
    <component :is="icon" class="mt-0.5 size-4" :class="tone.accent" aria-hidden="true" />
    <strong class="text-[0.78rem] leading-normal font-medium" :class="tone.accent">{{ node.label }}</strong>
    <p class="col-start-2 m-0 text-sm leading-relaxed text-foreground">{{ node.detail }}</p>
  </aside>
</template>
