<script setup lang="ts">
import type {VisualPlotNode} from '@/lib/visuals/types'
import D3PlotCanvas from '../plots/D3PlotCanvas.vue'

defineProps<{
  node: VisualPlotNode
}>()
</script>

<template>
  <section class="min-w-0">
    <div v-if="node.label" class="flex items-baseline justify-between gap-4">
      <h3 class="m-0 text-sm font-semibold text-foreground">{{ node.label }}</h3>
      <span v-if="node.unit" class="text-xs text-muted-foreground">{{ node.unit }}</span>
    </div>
    <D3PlotCanvas :node="node" />
  </section>
</template>
