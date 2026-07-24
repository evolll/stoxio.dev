<script setup lang="ts">
import type {VisualMetricNode} from '@/lib/visuals/types'

defineProps<{
  node: VisualMetricNode
}>()
</script>

<template>
  <section class="min-w-0 px-1 py-2 transition-colors hover:bg-muted/40">
    <span class="block text-xs leading-snug font-medium text-muted-foreground">{{ node.label }}</span>
    <div class="mt-1 flex flex-wrap items-baseline gap-1.5">
      <strong
        class="font-mono text-[1.35rem] leading-tight font-medium tabular-nums"
        :class="node.emphasis === 'strong' ? 'text-primary' : 'text-foreground'"
      >{{ node.value }}</strong>
      <span v-if="node.unit" class="text-[0.8rem] text-muted-foreground">{{ node.unit }}</span>
    </div>
    <p v-if="node.detail" class="mt-1 text-[0.8rem] leading-relaxed text-muted-foreground">{{ node.detail }}</p>
  </section>
</template>
