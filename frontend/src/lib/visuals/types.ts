export type VisualTone = 'neutral' | 'primary' | 'info' | 'success' | 'warning' | 'danger'
export type VisualEmphasis = 'normal' | 'strong'
export type VisualGroupStrategy = 'auto' | 'flow' | 'compare' | 'focus' | 'matrix'
export type VisualCurrency = 'CNY' | 'USD'
export type VisualPlotMark =
  | 'bar'
  | 'stacked-bar'
  | 'line'
  | 'area'
  | 'band-line'
  | 'scatter'
  | 'bubble'
  | 'pie'
  | 'donut'
  | 'waterfall'
  | 'range-bar'
  | 'dumbbell'
  | 'slope'
  | 'lollipop'
  | 'bullet'
  | 'histogram'
  | 'box'
  | 'heatmap'
  | 'quadrant'
  | 'funnel'
  | 'radar'
export type VisualFormat =
  | 'number'
  | 'percent'
  | 'compact'
  | 'currency'
export type VisualPlotScale = 'linear' | 'log'
export type VisualPlotStack = 'absolute' | 'percent'
export type VisualFlowStatus = 'acquired' | 'independent' | 'ipo' | 'licensed' | 'dissolved'
export type VisualTableCellState = 'hit' | 'open' | 'empty' | 'rejected'

export interface VisualHeader {
  title: string
  subtitle?: string
}

export interface VisualDirective {
  type: 'visual'
  header?: VisualHeader
  footer?: string
  body: VisualNode
}

export type VisualNode =
  | VisualGroupNode
  | VisualFallbackNode
  | VisualMetricNode
  | VisualListNode
  | VisualMarkdownNode
  | VisualCalloutNode
  | VisualEvidenceNode
  | VisualTimelineNode
  | VisualStepsNode
  | VisualPlotNode
  | VisualSankeyNode
  | VisualSunburstNode
  | VisualChordNode
  | VisualNetworkNode
  | VisualParallelNode
  | VisualFlowNode
  | VisualHierarchyNode
  | VisualTableNode

export interface VisualGroupNode {
  type: 'group'
  strategy: VisualGroupStrategy
  children: VisualNode[]
}

/** Renderer-owned placeholder for a child that cannot be displayed safely. */
export interface VisualFallbackNode {
  type: 'fallback'
  title?: string
}

export interface VisualMetricNode {
  type: 'metric'
  label: string
  value: string
  unit?: string
  detail?: string
  tone: VisualTone
  emphasis: VisualEmphasis
}

export interface VisualListItem {
  label: string
  detail?: string
  value?: string
  tone: VisualTone
}

export interface VisualListNode {
  type: 'list'
  label?: string
  marker: 'bullet' | 'check' | 'rank' | 'none'
  items: VisualListItem[]
}

export interface VisualMarkdownNode {
  type: 'markdown'
  content: string
}

export interface VisualCalloutNode {
  type: 'callout'
  label: string
  detail: string
  tone: VisualTone
}

export interface VisualEvidenceItem {
  basis: string
  fact: string
  interpretation?: string
  strength: 'strong' | 'moderate' | 'weak' | 'open'
}

export interface VisualEvidenceNode {
  type: 'evidence'
  label?: string
  items: VisualEvidenceItem[]
}

export interface VisualTimelineItem {
  time: string
  title: string
  detail?: string
  tag?: string
}

export interface VisualTimelineNode {
  type: 'timeline'
  label?: string
  items: VisualTimelineItem[]
}

export interface VisualStepItem {
  title: string
  detail?: string
  status?: 'done' | 'active' | 'pending'
}

export interface VisualStepsNode {
  type: 'steps'
  label?: string
  current?: number
  items: VisualStepItem[]
}

export type VisualDataValue = string | number
export type VisualDatum = Record<string, VisualDataValue>

export interface VisualEncodingChannel {
  field: string
  format?: VisualFormat
  currency?: VisualCurrency
  /** Semantic display label supplied by the agent, not a layout instruction. */
  label?: string
}

export interface VisualPlotEncoding {
  /** Canonical plot channels used by both the parser and renderers. */
  x: VisualEncodingChannel
  y: VisualEncodingChannel
  /** Semantic grouping series; the renderer chooses color, line style, or faceting. */
  series?: VisualEncodingChannel
  label?: VisualEncodingChannel
  size?: VisualEncodingChannel
  low?: VisualEncodingChannel
  high?: VisualEncodingChannel
  q1?: VisualEncodingChannel
  q3?: VisualEncodingChannel
  target?: VisualEncodingChannel
}

export type VisualPlotAnnotation =
  | VisualPointAnnotation
  | VisualReferenceLineAnnotation
  | VisualRangeAnnotation
  | VisualEventAnnotation

interface VisualAnnotationBase {
  label?: string
  tone: VisualTone
}

export interface VisualPointAnnotation extends VisualAnnotationBase {
  type: 'point'
  x: VisualDataValue
  series?: VisualDataValue
}

export interface VisualReferenceLineAnnotation extends VisualAnnotationBase {
  type: 'reference-line'
  value: number
}

export interface VisualRangeAnnotation extends VisualAnnotationBase {
  type: 'range'
  from: number
  to: number
}

export interface VisualEventAnnotation extends VisualAnnotationBase {
  type: 'event'
  x: VisualDataValue
}

export interface VisualPlotFacet {
  field: string
  shared: boolean
}

export interface VisualPlotLayer {
  mark: VisualPlotMark
  y: VisualEncodingChannel
  label?: VisualEncodingChannel
  low?: VisualEncodingChannel
  high?: VisualEncodingChannel
  target?: VisualEncodingChannel
}

export interface VisualPlotNode {
  type: 'plot'
  label?: string
  unit?: string
  mark: VisualPlotMark
  orientation: 'horizontal' | 'vertical'
  data: VisualDatum[]
  encoding: VisualPlotEncoding
  quadrantLabels?: VisualQuadrantLabels
  annotations: VisualPlotAnnotation[]
  scale: VisualPlotScale
  stack: VisualPlotStack
  facet?: VisualPlotFacet
  layers?: VisualPlotLayer[]
  /** Renderer-owned shared domain used by faceted plots. */
  domain?: VisualPlotDomain
}

export interface VisualPlotDomain {
  value?: [number, number]
}

export interface VisualQuadrantLabels {
  topLeft: string
  topRight: string
  bottomLeft: string
  bottomRight: string
}

export interface VisualFlowNodeItem {
  label: string
  detail?: string
  tone: VisualTone
  start?: number
  end?: number
  group?: string
  outcome?: string
  status?: VisualFlowStatus
}

export interface VisualFlowEdge {
  from: string
  to: string
  label?: string
  value?: number
  tone: VisualTone
  relation?: 'acquisition' | 'sale' | 'license' | 'partnership' | 'other'
}

export interface VisualFlowNode {
  type: 'flow'
  label?: string
  nodes: VisualFlowNodeItem[]
  edges: VisualFlowEdge[]
}

export interface VisualSankeyNodeItem {
  label: string
  detail?: string
  tone: VisualTone
}

export interface VisualSankeyLink {
  source: string
  target: string
  value: number
  label?: string
  tone: VisualTone
}

export interface VisualSankeyNode {
  type: 'sankey'
  label?: string
  nodes: VisualSankeyNodeItem[]
  links: VisualSankeyLink[]
}

export interface VisualSunburstNode {
  type: 'sunburst'
  label?: string
  root: VisualHierarchyItem
}

export interface VisualChordNodeItem {
  label: string
  tone: VisualTone
}

export interface VisualChordLink {
  source: string
  target: string
  value: number
  label?: string
  tone: VisualTone
}

export interface VisualChordNode {
  type: 'chord'
  label?: string
  nodes: VisualChordNodeItem[]
  links: VisualChordLink[]
}

export interface VisualNetworkNodeItem {
  label: string
  detail?: string
  tone: VisualTone
}

export interface VisualNetworkEdge {
  from: string
  to: string
  value?: number
  label?: string
  tone: VisualTone
}

export interface VisualNetworkNode {
  type: 'network'
  label?: string
  nodes: VisualNetworkNodeItem[]
  edges: VisualNetworkEdge[]
}

export interface VisualParallelDimension {
  key: string
  label: string
  format?: VisualFormat
  currency?: VisualCurrency
}

export interface VisualParallelRow {
  label: string
  detail?: string
  tone: VisualTone
  values: Record<string, number>
}

export interface VisualParallelNode {
  type: 'parallel'
  label?: string
  dimensions: VisualParallelDimension[]
  rows: VisualParallelRow[]
}

export interface VisualHierarchyItem {
  label: string
  detail?: string
  value?: number
  tone: VisualTone
  children?: VisualHierarchyItem[]
}

export interface VisualHierarchyNode {
  type: 'hierarchy'
  label?: string
  root: VisualHierarchyItem
}

export interface VisualTableColumn {
  key: string
  label: string
  type: 'text' | 'number' | 'percent' | 'currency' | 'status' | 'bar' | 'sparkline' | 'heatmap' | 'delta' | 'rank'
  format?: VisualFormat
  currency?: VisualCurrency
  group?: string
}

export interface VisualTableCell {
  value: VisualDataValue
  state?: VisualTableCellState
  detail?: string
  tone?: VisualTone
}

export type VisualTableValue = VisualDataValue | number[] | VisualTableCell
export type VisualTableValues = Record<string, VisualTableValue>

export interface VisualTableRow {
  values: VisualTableValues
  tone: VisualTone
  emphasis: VisualEmphasis
  kind: 'data' | 'subtotal' | 'total'
  group?: string
  note?: string
}

export interface VisualTableNode {
  type: 'table'
  label?: string
  mode: 'plain' | 'comparison'
  columns: VisualTableColumn[]
  rows: VisualTableRow[]
}

export type VisualContentNode = Exclude<VisualNode, VisualGroupNode>

export function isVisualLayoutNode(node: VisualNode): node is VisualGroupNode {
  return node.type === 'group'
}
