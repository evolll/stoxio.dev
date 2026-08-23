<script setup lang="ts">
import StepsCard from "@/components/chat/StepsCard.vue";
import type { VisualStepsNode } from "@/lib/visuals/types";

defineProps<{
    node: VisualStepsNode;
}>();
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <StepsCard :items="node.items" :current="node.current" />
  </section>
</template>
