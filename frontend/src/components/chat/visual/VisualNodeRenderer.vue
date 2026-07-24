<script setup lang="ts">
import {computed} from 'vue'
import {isVisualLayoutNode, type VisualNode} from '@/lib/visuals/types'
import {visualNodeRenderer} from './visualNodeRegistry'

const props = defineProps<{
  node: VisualNode
}>()

const gapClass = computed(() => {
  const gap = isVisualLayoutNode(props.node) ? props.node.gap : 'normal'
  return {compact: 'gap-2.5', normal: 'gap-4', relaxed: 'gap-6'}[gap]
})
const splitClass = computed(() => {
  if (props.node.type !== 'split') {
    return ''
  }
  return {
    '1:1': 'grid-cols-2 max-sm:grid-cols-1',
    '2:1': 'grid-cols-[minmax(0,2fr)_minmax(0,1fr)] max-sm:grid-cols-1',
    '3:2': 'grid-cols-[minmax(0,3fr)_minmax(0,2fr)] max-sm:grid-cols-1',
  }[props.node.ratio]
})
const gridClass = computed(() => {
  if (props.node.type !== 'grid') {
    return ''
  }
  return {
    2: 'grid-cols-2 max-[420px]:grid-cols-1',
    3: 'grid-cols-3 max-sm:grid-cols-2 max-[420px]:grid-cols-1',
    4: 'grid-cols-4 max-sm:grid-cols-2 max-[420px]:grid-cols-1',
    auto: 'grid-cols-[repeat(auto-fit,minmax(11rem,1fr))]',
  }[props.node.columns]
})
const contentRenderer = computed(() => isVisualLayoutNode(props.node)
  ? null
  : visualNodeRenderer(props.node.type))
</script>

<template>
  <div v-if="node.type === 'stack'" class="flex min-w-0 flex-col" :class="gapClass">
    <VisualNodeRenderer v-for="(child, index) in node.children" :key="index" :node="child" />
  </div>
  <div v-else-if="node.type === 'split'" class="grid min-w-0 items-start" :class="[gapClass, splitClass]">
    <VisualNodeRenderer v-for="(child, index) in node.children" :key="index" :node="child" />
  </div>
  <div v-else-if="node.type === 'grid'" class="grid min-w-0 items-start" :class="[gapClass, gridClass]">
    <VisualNodeRenderer v-for="(child, index) in node.children" :key="index" :node="child" />
  </div>
  <component :is="contentRenderer" v-else :node="node" />
</template>
