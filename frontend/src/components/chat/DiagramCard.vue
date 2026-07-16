<script setup lang="ts">
import {computed, shallowRef} from 'vue'
import {useI18n} from 'vue-i18n'
import {buildDiagramLayout} from '@/lib/controlledDiagram'
import type {DiagramEdge, DiagramNode} from '@/lib/types'
import DiagramCanvas from '@/components/chat/DiagramCanvas.vue'
import ZoomControls from '@/components/chat/ZoomControls.vue'

const props = defineProps<{
  title?: string
  nodes: DiagramNode[]
  edges: DiagramEdge[]
}>()

const {t} = useI18n()
const zoom = shallowRef(1)
const layout = computed(() => buildDiagramLayout(props.nodes, props.edges))

function zoomIn() {
  zoom.value = Math.min(3, zoom.value + 0.25)
}

function zoomOut() {
  zoom.value = Math.max(1, zoom.value - 0.25)
}

function resetZoom() {
  zoom.value = 1
}
</script>

<template>
  <div class="rounded-lg border border-border/60 bg-background p-3">
    <div class="mb-2 flex items-center justify-between gap-3">
      <div v-if="title" class="min-w-0 truncate text-sm font-medium text-foreground">
        {{ title }}
      </div>
      <div v-else class="text-sm font-medium text-foreground">
        {{ t('chat.diagram') }}
      </div>
      <ZoomControls
        :zoom="zoom"
        @zoom-in="zoomIn"
        @zoom-out="zoomOut"
        @reset="resetZoom"
      />
    </div>

    <DiagramCanvas
      v-if="layout.nodes.length"
      :layout="layout"
      :zoom="zoom"
      :title="title"
      class="max-h-[26rem]"
    />
    <div v-else class="text-sm text-muted-foreground">
      {{ t('chat.noDiagram') }}
    </div>
  </div>
</template>
