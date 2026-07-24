<script setup lang="ts">
import type {VisualDirective} from '@/lib/visuals/types'
import ResearchFigureShell from './ResearchFigureShell.vue'
import VisualNodeRenderer from './VisualNodeRenderer.vue'

defineProps<{
  directive: VisualDirective
}>()
</script>

<template>
  <ResearchFigureShell
    :header="directive.header"
    :footer="directive.footer"
  >
    <VisualNodeRenderer :node="directive.body" />
  </ResearchFigureShell>
</template>
