<script setup lang="ts">
import {shallowRef, useTemplateRef, watchEffect} from 'vue'
import {useResizeObserver} from '@vueuse/core'
import {forceCenter, forceCollide, forceLink, forceManyBody, forceSimulation, type SimulationLinkDatum, type SimulationNodeDatum} from 'd3-force'
import {select} from 'd3-selection'
import {useI18n} from 'vue-i18n'
import type {VisualNetworkNode, VisualNetworkNodeItem, VisualTone} from '@/lib/visuals/types'
import {visualPalette} from '@/lib/visuals/palette'

const props = defineProps<{
  node: VisualNetworkNode
}>()

interface LayoutNode extends VisualNetworkNodeItem, SimulationNodeDatum {
  id: string
}

interface LayoutLink extends SimulationLinkDatum<LayoutNode> {
  from: string
  to: string
  value?: number
  label?: string
  tone: VisualTone
}

const {locale} = useI18n()
const host = useTemplateRef<HTMLElement>('host')
const width = shallowRef(700)

useResizeObserver(host, (entries) => {
  const nextWidth = entries[0]?.contentRect.width
  if (nextWidth && nextWidth > 0) {
    width.value = Math.max(320, Math.round(nextWidth))
  }
})

watchEffect((onCleanup) => {
  const container = host.value
  if (!container) {
    return
  }
  const simulation = renderNetwork(container, props.node, width.value, locale.value)
  onCleanup(() => {
    simulation.stop()
    select(container).selectAll('*').remove()
  })
})

function renderNetwork(container: HTMLElement, node: VisualNetworkNode, chartWidth: number, currentLocale: string) {
  const chartHeight = Math.max(420, Math.min(560, 280 + node.nodes.length * 26))
  const nodes: LayoutNode[] = node.nodes.map((item) => ({...item, id: item.label}))
  const links: LayoutLink[] = node.edges.map((edge) => ({
    ...edge,
    source: edge.from,
    target: edge.to,
  }))
  const simulation = forceSimulation<LayoutNode>(nodes)
    .force('link', forceLink<LayoutNode, LayoutLink>(links).id((item) => item.id).distance(chartWidth < 560 ? 100 : 132).strength(0.8))
    .force('charge', forceManyBody<LayoutNode>().strength(-360))
    .force('center', forceCenter(chartWidth / 2, chartHeight / 2))
    .force('collide', forceCollide<LayoutNode>().radius((item) => collisionRadius(item)).strength(0.95))
    .stop()
  for (let index = 0; index < 220; index += 1) {
    simulation.tick()
  }
  for (const item of nodes) {
    item.x = Math.max(44, Math.min(chartWidth - 44, item.x ?? chartWidth / 2))
    item.y = Math.max(44, Math.min(chartHeight - 44, item.y ?? chartHeight / 2))
  }

  const svg = select(container)
    .append('svg')
    .attr('viewBox', `0 0 ${chartWidth} ${chartHeight}`)
    .attr('width', chartWidth)
    .attr('height', chartHeight)
    .attr('role', 'img')
    .attr('aria-label', node.label ?? 'Network diagram')
    .attr('data-visual-svg', 'true')
    .attr('class', 'block h-auto w-full overflow-visible')
  const edgeSelection = svg.append('g')
    .selectAll<SVGLineElement, LayoutLink>('line')
    .data(links)
    .join('line')
    .attr('x1', (item) => nodePosition(item.source).x)
    .attr('y1', (item) => nodePosition(item.source).y)
    .attr('x2', (item) => nodePosition(item.target).x)
    .attr('y2', (item) => nodePosition(item.target).y)
    .attr('stroke-width', (item) => Math.max(2, 1 + Math.min(4, item.value ?? 0)))
    .attr('class', (item, index) => `${visualPalette(item.tone, index).edge} opacity-50 transition-opacity motion-reduce:transition-none`)
    .attr('pointer-events', 'stroke')
  edgeSelection.append('title').text((item) => edgeReadout(item, currentLocale))
  const edgeHitSelection = svg.append('g')
    .selectAll<SVGLineElement, LayoutLink>('line')
    .data(links)
    .join('line')
    .attr('x1', (item) => nodePosition(item.source).x)
    .attr('y1', (item) => nodePosition(item.source).y)
    .attr('x2', (item) => nodePosition(item.target).x)
    .attr('y2', (item) => nodePosition(item.target).y)
    .attr('stroke', 'transparent')
    .attr('stroke-width', 14)
    .attr('pointer-events', 'stroke')
    .attr('class', 'cursor-pointer')
  const edgeLabels = svg.append('g')
    .selectAll<SVGTextElement, LayoutLink>('text')
    .data(links.filter((item) => item.label || item.value !== undefined))
    .join('text')
    .attr('x', (item) => (nodePosition(item.source).x + nodePosition(item.target).x) / 2)
    .attr('y', (item) => (nodePosition(item.source).y + nodePosition(item.target).y) / 2 - 4)
    .attr('text-anchor', 'middle')
    .attr('font-family', 'inherit')
    .attr('font-size', 10)
    .attr('class', 'pointer-events-none fill-muted-foreground tabular-nums')
    .attr('paint-order', 'stroke')
    .attr('stroke', 'var(--background)')
    .attr('stroke-width', 4)
    .attr('stroke-linejoin', 'round')
    .text((item) => item.label ?? formatValue(item.value ?? 0, currentLocale))
  const degree = new Map(nodes.map((item) => [item.id, 0]))
  for (const link of links) {
    degree.set(nodeId(link.source), (degree.get(nodeId(link.source)) ?? 0) + 1)
    degree.set(nodeId(link.target), (degree.get(nodeId(link.target)) ?? 0) + 1)
  }
  const nodeSelection = svg.append('g')
    .selectAll<SVGGElement, LayoutNode>('g')
    .data(nodes)
    .join('g')
    .attr('transform', (item) => `translate(${nodePosition(item).x},${nodePosition(item).y})`)
    .attr('role', 'graphics-symbol')
    .attr('aria-label', (item) => nodeReadout(item))
    .attr('class', 'cursor-pointer outline-none transition-opacity motion-reduce:transition-none')
  const nodeCircles = nodeSelection.append('circle')
    .attr('r', (item) => Math.min(18, 9 + (degree.get(item.id) ?? 0) * 1.4))
    .attr('stroke-width', 1.5)
    .attr('class', (item, index) => `${visualPalette(item.tone, index).fill} ${visualPalette(item.tone, index).stroke} transition-colors motion-reduce:transition-none`)
  nodeSelection.append('title').text((item) => nodeReadout(item))
  nodeSelection.append('text')
    .attr('x', (item) => (nodePosition(item).x >= chartWidth / 2 ? -14 : 14))
    .attr('y', 4)
    .attr('text-anchor', (item) => nodePosition(item).x >= chartWidth / 2 ? 'end' : 'start')
    .attr('font-family', 'inherit')
    .attr('font-size', 12)
    .attr('font-weight', 500)
    .attr('class', 'pointer-events-none fill-foreground')
    .text((item) => item.label)
  nodeSelection.on('pointerenter', (_event, item) => activate(item))
    .on('pointerleave', clear)
  edgeHitSelection.on('pointerenter', (_event, link) => activateLink(link)).on('pointerleave', clear)

  function activate(item: LayoutNode): void {
    const related = new Set<string>([item.id])
    for (const link of links) {
      if (nodeId(link.source) === item.id || nodeId(link.target) === item.id) {
        related.add(nodeId(link.source))
        related.add(nodeId(link.target))
      }
    }
    nodeSelection.classed('opacity-20', (candidate) => !related.has(candidate.id))
    edgeSelection.classed('opacity-15', (link) => !related.has(nodeId(link.source)) || !related.has(nodeId(link.target)))
    edgeLabels.classed('opacity-20', (link) => !related.has(nodeId(link.source)) || !related.has(nodeId(link.target)))
    nodeCircles.attr('stroke-width', (candidate) => candidate.id === item.id ? 2.5 : 1.5)
  }

  function activateLink(link: LayoutLink): void {
    const source = nodeId(link.source)
    const target = nodeId(link.target)
    const related = new Set([source, target])
    nodeSelection.classed('opacity-20', (candidate) => !related.has(candidate.id))
    edgeSelection.classed('opacity-15', (candidate) => candidate !== link)
    edgeLabels.classed('opacity-20', (candidate) => candidate !== link)
    nodeCircles.attr('stroke-width', (candidate) => related.has(candidate.id) ? 2.5 : 1.5)
  }

  function clear(): void {
    nodeSelection.classed('opacity-20', false)
    edgeSelection.classed('opacity-15', false)
    edgeLabels.classed('opacity-20', false)
    nodeCircles.attr('stroke-width', 1.5)
  }
  return simulation
}

function collisionRadius(item: LayoutNode): number {
  return Math.min(96, 34 + item.label.length * 2.2)
}

function nodePosition(value: string | number | LayoutNode): {x: number; y: number} {
  if (typeof value !== 'object') {
    return {x: 0, y: 0}
  }
  return {x: value.x ?? 0, y: value.y ?? 0}
}

function nodeId(value: string | number | LayoutNode): string {
  return typeof value === 'object' ? value.id : String(value)
}

function nodeReadout(item: LayoutNode): string {
  const detail = item.detail ? `: ${item.detail}` : ''
  return `${item.label}${detail}`
}

function edgeReadout(item: LayoutLink, currentLocale: string): string {
  const label = item.label ? `, ${item.label}` : ''
  const value = item.value === undefined ? '' : `: ${formatValue(item.value, currentLocale)}`
  return `${nodeId(item.source)} -> ${nodeId(item.target)}${value}${label}`
}

function formatValue(value: number, currentLocale: string): string {
  return new Intl.NumberFormat(currentLocale, {maximumFractionDigits: 1}).format(value)
}
</script>

<template>
  <section class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div ref="host" class="min-w-0" />
  </section>
</template>
