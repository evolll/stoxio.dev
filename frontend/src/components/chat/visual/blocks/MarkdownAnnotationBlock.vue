<script setup lang="ts">
import MarkdownText from '@/components/MarkdownText.vue'
import type {VisualMarkdownNode} from '@/lib/visuals/types'

defineProps<{
  node: VisualMarkdownNode
}>()
</script>

<template>
  <aside
    data-visual-markdown
    class="min-w-0 rounded-lg bg-muted/55 px-4 py-3"
  >
    <MarkdownText :source="node.content" class="text-sm" />
  </aside>
</template>
