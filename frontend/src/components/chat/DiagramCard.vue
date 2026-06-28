<script setup lang="ts">
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import {buildDiagramLayout, diagramTagTheme} from '@/lib/controlledDiagram'
import type {DiagramLayoutEdge, DiagramLayoutNode} from '@/lib/controlledDiagram'
import type {DiagramEdge, DiagramNode} from '@/lib/types'

const props = defineProps<{
  title?: string
  nodes: DiagramNode[]
  edges: DiagramEdge[]
}>()

const { t } = useI18n()

const layout = computed(() => buildDiagramLayout(props.nodes, props.edges))

const viewBox = computed(() => `0 0 ${layout.value.width} ${layout.value.height}`)

const labeledEdges = computed(() => layout.value.edges.filter((edge) => edge.label))

function nodeThemeClass(node: DiagramLayoutNode): string {
  return diagramTagTheme(node.tag).nodeClass
}

function tagMarkerClass(node: DiagramLayoutNode): string {
  return diagramTagTheme(node.tag).markerClass
}

function tagLabel(node: DiagramLayoutNode): string {
  return diagramTagTheme(node.tag).label
}

function titleLines(node: DiagramLayoutNode): string[] {
  return linesFromText(node.label, 23, 2)
}

function detailLines(node: DiagramLayoutNode): string[] {
  return node.detail ? linesFromText(node.detail, 28, 1) : []
}

function edgeLabelWidth(edge: DiagramLayoutEdge): number {
  if (!edge.label) {
    return 0
  }

  return Math.max(44, Math.min(118, edge.label.length * 6 + 18))
}

function linesFromText(text: string, maxLineLength: number, maxLines: number): string[] {
  const words = text.split(' ').filter((word) => word.length > 0)
  const lines: string[] = []

  if (words.length === 0) {
    return splitLongText(text, maxLineLength, maxLines)
  }

  let currentLine = ''

  for (const word of words) {
    if (word.length > maxLineLength) {
      if (currentLine) {
        lines.push(currentLine)
        currentLine = ''
      }

      for (const chunk of splitLongText(word, maxLineLength, maxLines - lines.length)) {
        lines.push(chunk)
      }
    } else if (!currentLine) {
      currentLine = word
    } else if (currentLine.length + word.length + 1 <= maxLineLength) {
      currentLine = `${currentLine} ${word}`
    } else {
      lines.push(currentLine)
      currentLine = word
    }

    if (lines.length >= maxLines) {
      break
    }
  }

  if (currentLine && lines.length < maxLines) {
    lines.push(currentLine)
  }

  return lines.map((line, index) => index === maxLines - 1 ? ellipsize(line, maxLineLength) : line)
}

function splitLongText(text: string, maxLineLength: number, maxLines: number): string[] {
  const lines: string[] = []
  let index = 0

  while (index < text.length && lines.length < maxLines) {
    lines.push(text.slice(index, index + maxLineLength))
    index += maxLineLength
  }

  return lines.map((line, lineIndex) => lineIndex === maxLines - 1 ? ellipsize(line, maxLineLength) : line)
}

function ellipsize(text: string, maxLength: number): string {
  if (text.length <= maxLength) {
    return text
  }

  if (maxLength <= 1) {
    return text.slice(0, maxLength)
  }

  return `${text.slice(0, maxLength - 1)}...`
}
</script>

<template>
  <div class="rounded-lg border border-border/60 bg-background p-3">
    <div v-if="title" class="mb-2 flex items-center justify-between gap-3">
      <div class="min-w-0 truncate text-sm font-medium text-foreground">
        {{ title }}
      </div>
      <div class="shrink-0 rounded-full border border-border bg-secondary px-2 py-0.5 text-[10px] font-medium text-secondary-foreground">
        diagram
      </div>
    </div>

    <div v-if="layout.nodes.length" class="overflow-hidden rounded-md border border-border/60 bg-card">
      <svg
        class="diagram-svg"
        :viewBox="viewBox"
        role="img"
        :aria-label="title || 'Diagram'"
      >
        <g class="diagram-edges">
          <path
            v-for="edge in layout.edges"
            :key="edge.id"
            class="diagram-edge"
            :d="edge.path"
          />
        </g>

        <g class="diagram-edge-labels">
          <g
            v-for="edge in labeledEdges"
            :key="`${edge.id}-label`"
            class="diagram-edge-label"
          >
            <rect
              :x="edge.labelX - edgeLabelWidth(edge) / 2"
              :y="edge.labelY - 10"
              :width="edgeLabelWidth(edge)"
              height="20"
              rx="10"
            />
            <text
              :x="edge.labelX"
              :y="edge.labelY + 3.5"
              text-anchor="middle"
            >
              {{ edge.label }}
            </text>
          </g>
        </g>

        <g class="diagram-nodes">
          <g
            v-for="node in layout.nodes"
            :key="node.id"
            class="diagram-node"
            :class="nodeThemeClass(node)"
            :transform="`translate(${node.x} ${node.y})`"
          >
            <rect
              class="diagram-node-box"
              :width="node.width"
              :height="node.height"
              rx="8"
            />
            <rect
              class="diagram-tag-pill"
              :class="tagMarkerClass(node)"
              x="14"
              y="13"
              width="74"
              height="22"
              rx="11"
            />
            <text class="diagram-tag-label" x="51" y="28" text-anchor="middle">
              {{ tagLabel(node) }}
            </text>
            <text class="diagram-node-title" x="14" y="55">
              <tspan
                v-for="(line, index) in titleLines(node)"
                :key="`${node.id}-title-${index}`"
                x="14"
                :dy="index === 0 ? 0 : 17"
              >
                {{ line }}
              </tspan>
            </text>
            <text v-if="detailLines(node).length" class="diagram-node-detail" x="14" y="83">
              <tspan
                v-for="(line, index) in detailLines(node)"
                :key="`${node.id}-detail-${index}`"
                x="14"
              >
                {{ line }}
              </tspan>
            </text>
          </g>
        </g>
      </svg>
    </div>
    <div v-else class="text-sm text-muted-foreground">
      {{ t('chat.noDiagram') }}
    </div>
  </div>
</template>

<style scoped>
.diagram-svg {
  display: block;
  width: 100%;
  height: auto;
}

.diagram-edge {
  fill: none;
  stroke: color-mix(in srgb, var(--muted-foreground) 58%, transparent);
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.35;
}

.diagram-edge-label rect {
  fill: var(--background);
  stroke: var(--border);
  stroke-width: 1;
}

.diagram-edge-label text {
  fill: var(--muted-foreground);
  font-size: 10.5px;
  font-weight: 550;
}

.diagram-node-box {
  stroke-width: 1;
}

.diagram-node-secondary .diagram-node-box {
  fill: var(--background);
  stroke: var(--border);
}

.diagram-node-primary .diagram-node-box {
  fill: color-mix(in srgb, var(--primary) 7%, var(--background));
  stroke: color-mix(in srgb, var(--primary) 22%, var(--border));
}

.diagram-node-info .diagram-node-box {
  fill: color-mix(in srgb, var(--chart-2) 8%, var(--background));
  stroke: color-mix(in srgb, var(--chart-2) 24%, var(--border));
}

.diagram-node-warning .diagram-node-box {
  fill: color-mix(in srgb, var(--chart-4) 10%, var(--background));
  stroke: color-mix(in srgb, var(--chart-4) 26%, var(--border));
}

.diagram-node-danger .diagram-node-box {
  fill: color-mix(in srgb, var(--destructive) 7%, var(--background));
  stroke: color-mix(in srgb, var(--destructive) 24%, var(--border));
}

.diagram-node-success .diagram-node-box {
  fill: color-mix(in srgb, var(--chart-3) 8%, var(--background));
  stroke: color-mix(in srgb, var(--chart-3) 24%, var(--border));
}

.diagram-tag-pill {
  stroke-width: 1;
}

.diagram-marker-secondary {
  fill: var(--secondary);
  stroke: var(--border);
}

.diagram-marker-primary {
  fill: color-mix(in srgb, var(--primary) 12%, var(--background));
  stroke: color-mix(in srgb, var(--primary) 30%, var(--border));
}

.diagram-marker-info {
  fill: color-mix(in srgb, var(--chart-2) 13%, var(--background));
  stroke: color-mix(in srgb, var(--chart-2) 32%, var(--border));
}

.diagram-marker-warning {
  fill: color-mix(in srgb, var(--chart-4) 16%, var(--background));
  stroke: color-mix(in srgb, var(--chart-4) 36%, var(--border));
}

.diagram-marker-danger {
  fill: color-mix(in srgb, var(--destructive) 12%, var(--background));
  stroke: color-mix(in srgb, var(--destructive) 32%, var(--border));
}

.diagram-marker-success {
  fill: color-mix(in srgb, var(--chart-3) 13%, var(--background));
  stroke: color-mix(in srgb, var(--chart-3) 32%, var(--border));
}

.diagram-tag-label {
  fill: var(--foreground);
  font-size: 10.5px;
  font-weight: 650;
}

.diagram-node-title {
  fill: var(--foreground);
  font-size: 12.5px;
  font-weight: 650;
}

.diagram-node-detail {
  fill: var(--muted-foreground);
  font-size: 11px;
  font-weight: 500;
}
</style>
