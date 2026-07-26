<script setup lang="ts">
import {computed, shallowRef, useTemplateRef, watchEffect} from 'vue'
import {select} from 'd3-selection'
import {scaleBand} from 'd3-scale'
import {useResizeObserver} from '@vueuse/core'
import type {VisualFlowNode} from '@/lib/visuals/types'
import {visualPalette} from '@/lib/visuals/palette'
import {truncateLabel} from '@/lib/visuals/geometry/shared'
import LifecycleFlowBlock from './LifecycleFlowBlock.vue'

interface FlowPosition {
  x: number
  y: number
}

interface FlowRoute {
  side: 'bottom' | 'top'
  lane: number
}

interface FlowPorts {
  fromY: number
  toY: number
}

const props = defineProps<{
  node: VisualFlowNode
}>()

const lifecycle = computed(() => props.node.nodes.length > 0
  && props.node.nodes.every((item) => item.start !== undefined && item.end !== undefined))

const host = useTemplateRef<HTMLElement>('host')
const width = shallowRef(700)
const svg = computed(() => host.value)
let markerSequence = 0

useResizeObserver(host, (entries) => {
  const nextWidth = entries[0]?.contentRect.width
  if (nextWidth && nextWidth > 0) {
    width.value = Math.max(320, Math.round(nextWidth))
  }
})

watchEffect((onCleanup) => {
  const container = svg.value
  if (!container) {
    return
  }
  renderFlow(container, props.node, width.value)
  onCleanup(() => {
    select(container).selectAll('*').remove()
  })
})

function renderFlow(container: HTMLElement, node: VisualFlowNode, chartWidth: number): void {
  const nodeWidth = chartWidth < 480 ? 150 : 176
  const rowGap = 16
  const columnGap = 48
  const levels = createLevels(node)
  const incomingEdges = new Map<string, VisualFlowNode['edges']>()
  const outgoingEdges = new Map<string, VisualFlowNode['edges']>()
  for (const edge of node.edges) {
    const incoming = incomingEdges.get(edge.to) ?? []
    incoming.push(edge)
    incomingEdges.set(edge.to, incoming)
    const outgoing = outgoingEdges.get(edge.from) ?? []
    outgoing.push(edge)
    outgoingEdges.set(edge.from, outgoing)
  }
  const maxPortCount = Math.max(
    ...node.nodes.map((item) => Math.max(incomingEdges.get(item.label)?.length ?? 0, outgoingEdges.get(item.label)?.length ?? 0)),
    1,
  )
  const nodeHeight = Math.max(64, Math.min(132, maxPortCount * 16 + 16))
  const maxRows = Math.max(...levels.map((level) => level.length), 1)
  const layoutWidth = Math.max(
    chartWidth,
    levels.length * nodeWidth + Math.max(0, levels.length - 1) * columnGap + 48,
  )
  const levelByLabel = new Map(levels.flatMap((labels, level) => labels.map((label) => [label, level] as const)))
  const routes = new Map<VisualFlowNode['edges'][number], FlowRoute>()
  let topLane = 0
  let bottomLane = 0
  for (const edge of node.edges) {
    const fromLevel = levelByLabel.get(edge.from) ?? 0
    const toLevel = levelByLabel.get(edge.to) ?? 0
    const isForward = toLevel > fromLevel
    const crossesColumn = Math.abs(toLevel - fromLevel) > 1
    if (isForward && !crossesColumn) {
      continue
    }
    const side = isForward ? 'top' : 'bottom'
    routes.set(edge, {side, lane: side === 'top' ? topLane++ : bottomLane++})
  }
  const routeLaneCount = Math.max(topLane, bottomLane, 1)
  const routeLaneGap = 12
  const routeMargin = 24 + routeLaneCount * routeLaneGap
  const chartHeight = Math.max(320, maxRows * (nodeHeight + rowGap) + routeMargin * 2)
  const columns = scaleBand(Array.from({length: levels.length}, (_value, index) => String(index)), [24, layoutWidth - nodeWidth - 24]).padding(0)
  const positions = new Map<string, FlowPosition>()
  for (const [level, labels] of levels.entries()) {
    const rows = scaleBand(labels, [routeMargin, chartHeight - nodeHeight - routeMargin]).padding(0.2)
    for (const label of labels) {
      positions.set(label, {
        x: columns(String(level)) ?? 24,
        y: rows(label) ?? 24,
      })
    }
  }
  const edgePorts = new Map<VisualFlowNode['edges'][number], FlowPorts>()
  for (const edge of node.edges) {
    const fromPosition = positions.get(edge.from)
    const toPosition = positions.get(edge.to)
    if (!fromPosition || !toPosition) {
      continue
    }
    const outgoing = outgoingEdges.get(edge.from) ?? []
    const incoming = incomingEdges.get(edge.to) ?? []
    const outgoingIndex = Math.max(0, outgoing.indexOf(edge))
    const incomingIndex = Math.max(0, incoming.indexOf(edge))
    edgePorts.set(edge, {
      fromY: fromPosition.y + nodeHeight * (outgoingIndex + 1) / (outgoing.length + 1),
      toY: toPosition.y + nodeHeight * (incomingIndex + 1) / (incoming.length + 1),
    })
  }
  const root = select(container)
    .append('svg')
    .attr('viewBox', `0 0 ${layoutWidth} ${chartHeight}`)
    .attr('width', layoutWidth)
    .attr('height', chartHeight)
    .attr('role', 'img')
    .attr('aria-label', node.label ?? 'Flow diagram')
    .attr('data-visual-svg', 'true')
    .attr('class', 'block h-auto max-w-none overflow-visible')
  const markerId = `visual-flow-arrow-${markerSequence++}`
  const marker = root.append('defs').append('marker')
    .attr('id', markerId)
    .attr('viewBox', '0 0 8 8')
    .attr('refX', 7)
    .attr('refY', 4)
    .attr('markerWidth', 6)
    .attr('markerHeight', 6)
    .attr('orient', 'auto-start-reverse')
  marker.append('path')
    .attr('d', 'M 0 0 L 8 4 L 0 8 z')
    .attr('class', 'fill-muted-foreground')
  const edgeLayer = root.append('g')
  const maximumEdgeValue = Math.max(...node.edges.map((edge) => Math.abs(edge.value ?? 0)), 1)
  const edgeSelection = edgeLayer.selectAll<SVGGElement, VisualFlowNode['edges'][number]>('g')
    .data(node.edges)
    .join('g')
    .attr('aria-hidden', 'true')
    .attr('class', 'transition-opacity motion-reduce:transition-none')
  const edgePaths = edgeSelection.append('path')
    .attr('d', (edge) => edgePath(positions.get(edge.from), positions.get(edge.to), nodeWidth, nodeHeight, chartHeight, routes.get(edge), edgePorts.get(edge), routeMargin, routeLaneGap))
    .attr('fill', 'none')
    .attr('marker-end', `url(#${markerId})`)
    .attr('stroke-width', (edge) => edge.value === undefined ? 1.5 : 1.5 + Math.abs(edge.value) / maximumEdgeValue * 2.5)
    .attr('class', (edge) => `${visualPalette(edge.tone, edgeIndex(edge)).edge} transition-colors motion-reduce:transition-none`)
    .attr('pointer-events', 'stroke')
  edgeSelection.filter((edge) => Boolean(edge.label || edge.value !== undefined)).append('text')
    .attr('x', (edge) => edgeLabelPosition(positions.get(edge.from), positions.get(edge.to), nodeWidth, nodeHeight, chartHeight, routes.get(edge), edgePorts.get(edge), routeMargin, routeLaneGap).x)
    .attr('y', (edge) => edgeLabelPosition(positions.get(edge.from), positions.get(edge.to), nodeWidth, nodeHeight, chartHeight, routes.get(edge), edgePorts.get(edge), routeMargin, routeLaneGap).y)
    .attr('text-anchor', 'middle')
    .attr('font-family', 'inherit')
    .attr('font-size', 11)
    .attr('class', 'pointer-events-none fill-muted-foreground')
    .attr('paint-order', 'stroke')
    .attr('stroke', 'var(--background)')
    .attr('stroke-width', 4)
    .attr('stroke-linejoin', 'round')
    .text((edge) => truncateLabel(edge.label ?? String(edge.value ?? ''), 18))
  const edgeHitPaths = root.append('g')
    .selectAll<SVGPathElement, VisualFlowNode['edges'][number]>('path')
    .data(node.edges)
    .join('path')
    .attr('d', (edge) => edgePath(positions.get(edge.from), positions.get(edge.to), nodeWidth, nodeHeight, chartHeight, routes.get(edge), edgePorts.get(edge), routeMargin, routeLaneGap))
    .attr('fill', 'none')
    .attr('stroke', 'transparent')
    .attr('stroke-width', 14)
    .attr('pointer-events', 'stroke')
    .attr('class', 'cursor-pointer')
  const nodeSelection = root.append('g')
    .selectAll<SVGGElement, VisualFlowNode['nodes'][number]>('g')
    .data(node.nodes)
    .join('g')
    .attr('transform', (item) => {
      const position = positions.get(item.label) ?? {x: 24, y: 24}
      return `translate(${position.x},${position.y})`
    })
    .attr('role', 'graphics-symbol')
    .attr('aria-label', (item) => item.detail ? `${item.label}: ${item.detail}` : item.label)
    .attr('class', 'cursor-pointer outline-none transition-opacity motion-reduce:transition-none')
  const nodeRects = nodeSelection.append('rect')
    .attr('width', nodeWidth)
    .attr('height', nodeHeight)
    .attr('rx', 10)
    .attr('stroke-width', 1)
    .attr('class', (item, index) => `${visualPalette(item.tone, index).surface} ${visualPalette(item.tone, index).stroke} transition-colors motion-reduce:transition-none`)
  nodeSelection.append('rect')
    .attr('width', 4)
    .attr('height', nodeHeight)
    .attr('rx', 2)
    .attr('class', (item, index) => `${visualPalette(item.tone, index).fill} pointer-events-none`)
  nodeSelection.append('title')
    .text((item) => item.detail ? `${item.label}: ${item.detail}` : item.label)
  nodeSelection.append('text')
    .attr('x', nodeWidth / 2)
    .attr('y', 22)
    .attr('text-anchor', 'middle')
    .attr('font-family', 'inherit')
    .attr('font-size', 13)
    .attr('font-weight', 500)
    .attr('class', 'pointer-events-none fill-foreground')
    .text((item) => truncateLabel(item.label, nodeWidth < 160 ? 13 : 16))
  nodeSelection.filter((item) => Boolean(item.detail)).append('text')
    .attr('x', nodeWidth / 2)
    .attr('y', 45)
    .attr('text-anchor', 'middle')
    .attr('font-family', 'inherit')
    .attr('font-size', 10.5)
    .attr('class', 'pointer-events-none fill-muted-foreground')
    .text((item) => truncateLabel(item.detail ?? '', nodeWidth < 160 ? 18 : 22))
  nodeSelection.on('pointerenter', (_event, item) => {
    activate(item)
  }).on('pointerleave', clear)
  edgeHitPaths.on('pointerenter', (_event, edge) => activateEdge(edge)).on('pointerleave', clear)

  function activate(item: VisualFlowNode['nodes'][number]): void {
    const related = new Set(node.edges.flatMap((edge) => edge.from === item.label || edge.to === item.label ? [edge.from, edge.to] : []))
    nodeSelection.classed('opacity-25', (candidate) => candidate.label !== item.label && !related.has(candidate.label))
    edgeSelection.classed('opacity-25', (edge) => edge.from !== item.label && edge.to !== item.label)
    nodeRects.attr('stroke-width', (candidate) => candidate.label === item.label ? 2 : 1)
    edgePaths.attr('stroke-width', (edge) => {
      if (edge.from !== item.label && edge.to !== item.label) {
        return edge.value === undefined ? 1.5 : 1.5 + Math.abs(edge.value) / maximumEdgeValue * 2.5
      }
      return edge.value === undefined ? 2 : 2 + Math.abs(edge.value) / maximumEdgeValue * 2.5
    })
  }

  function activateEdge(edge: VisualFlowNode['edges'][number]): void {
    const related = new Set([edge.from, edge.to])
    nodeSelection.classed('opacity-25', (candidate) => !related.has(candidate.label))
    edgeSelection.classed('opacity-25', (candidate) => candidate !== edge)
    nodeRects.attr('stroke-width', (candidate) => related.has(candidate.label) ? 2 : 1)
    edgePaths.attr('stroke-width', (candidate) => candidate === edge
      ? (candidate.value === undefined ? 2.5 : 2.5 + Math.abs(candidate.value) / maximumEdgeValue * 2.5)
      : (candidate.value === undefined ? 1.5 : 1.5 + Math.abs(candidate.value) / maximumEdgeValue * 2.5))
  }

  function clear(): void {
    nodeSelection.classed('opacity-25', false)
    edgeSelection.classed('opacity-25', false)
    nodeRects.attr('stroke-width', 1)
    edgePaths.attr('stroke-width', (edge) => edge.value === undefined ? 1.5 : 1.5 + Math.abs(edge.value) / maximumEdgeValue * 2.5)
  }

  function edgeIndex(edge: VisualFlowNode['edges'][number]): number {
    return node.edges.indexOf(edge)
  }
}

function createLevels(node: VisualFlowNode): string[][] {
  const incoming = new Map(node.nodes.map((item) => [item.label, 0]))
  const outgoing = new Map<string, string[]>()
  for (const edge of node.edges) {
    incoming.set(edge.to, (incoming.get(edge.to) ?? 0) + 1)
    const targets = outgoing.get(edge.from) ?? []
    targets.push(edge.to)
    outgoing.set(edge.from, targets)
  }
  const remaining = new Set(node.nodes.map((item) => item.label))
  const levels: string[][] = []
  while (remaining.size > 0) {
    const current = Array.from(remaining).filter((label) => (incoming.get(label) ?? 0) === 0)
    const selected = current.length > 0 ? current : [Array.from(remaining)[0] as string]
    levels.push(selected)
    for (const label of selected) {
      remaining.delete(label)
      for (const target of outgoing.get(label) ?? []) {
        incoming.set(target, Math.max(0, (incoming.get(target) ?? 0) - 1))
      }
    }
  }
  return levels
}

function edgePath(
  from: FlowPosition | undefined,
  to: FlowPosition | undefined,
  nodeWidth: number,
  nodeHeight: number,
  chartHeight: number,
  route: FlowRoute | undefined,
  ports: FlowPorts | undefined,
  routeMargin: number,
  routeLaneGap: number,
): string {
  if (!from || !to) {
    return ''
  }
  if (!route) {
    const fromY = ports?.fromY ?? from.y + nodeHeight / 2
    const toY = ports?.toY ?? to.y + nodeHeight / 2
    const startX = from.x + nodeWidth
    const endX = to.x
    const controlX = (startX + endX) / 2
    return `M${startX},${fromY} C${controlX},${fromY} ${controlX},${toY} ${endX},${toY}`
  }
  const fromY = ports?.fromY ?? from.y + nodeHeight / 2
  const toY = ports?.toY ?? to.y + nodeHeight / 2
  const isForward = route.side === 'top'
  const startX = isForward ? from.x + nodeWidth : from.x
  const endX = isForward ? to.x : to.x + nodeWidth
  const routeY = channelY(chartHeight, route, routeMargin, routeLaneGap)
  const startControlX = isForward ? startX + 24 : startX - 24
  const endControlX = isForward ? endX - 24 : endX + 24
  return `M${startX},${fromY} C${startControlX},${fromY} ${startControlX},${routeY} ${startControlX},${routeY} H${endControlX} C${endControlX},${routeY} ${endControlX},${toY} ${endX},${toY}`
}

function edgeLabelPosition(
  from: FlowPosition | undefined,
  to: FlowPosition | undefined,
  nodeWidth: number,
  nodeHeight: number,
  chartHeight: number,
  route: FlowRoute | undefined,
  ports: FlowPorts | undefined,
  routeMargin: number,
  routeLaneGap: number,
): {x: number; y: number} {
  if (!from || !to) {
    return {x: 0, y: 0}
  }
  if (!route) {
    return {
      x: (from.x + nodeWidth + to.x) / 2,
      y: ((ports?.fromY ?? from.y + nodeHeight / 2) + (ports?.toY ?? to.y + nodeHeight / 2)) / 2 - 6,
    }
  }
  const isForward = route.side === 'top'
  return {
    x: (from.x + to.x + nodeWidth) / 2,
    y: channelY(chartHeight, route, routeMargin, routeLaneGap) - (isForward ? 3 : -3),
  }
}

function channelY(chartHeight: number, route: FlowRoute, routeMargin: number, routeLaneGap: number): number {
  return route.side === 'top'
    ? routeMargin - 10 - route.lane * routeLaneGap
    : chartHeight - routeMargin + 10 + route.lane * routeLaneGap
}
</script>

<template>
  <LifecycleFlowBlock v-if="lifecycle" :node="node" />
  <section v-else class="min-w-0">
    <h3 v-if="node.label" class="mb-2 text-sm font-semibold text-foreground">{{ node.label }}</h3>
    <div ref="host" class="min-w-0 overflow-x-auto" />
  </section>
</template>
