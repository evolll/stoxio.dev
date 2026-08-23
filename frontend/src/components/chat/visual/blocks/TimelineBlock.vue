<script setup lang="ts">
import TimelineCard from "@/components/chat/TimelineCard.vue";
import type { VisualTimelineNode } from "@/lib/visuals/types";

defineProps<{
    node: VisualTimelineNode;
}>();
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <TimelineCard :items="node.items" />
  </section>
</template>
