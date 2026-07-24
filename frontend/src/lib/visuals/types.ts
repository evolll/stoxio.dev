export type VisualTone = 'neutral' | 'primary' | 'info' | 'success' | 'warning' | 'danger'
export type VisualEmphasis = 'normal' | 'strong'
export type VisualGap = 'compact' | 'normal' | 'relaxed'
export type VisualFormat =
  | 'number-0'
  | 'number-1'
  | 'percent-0'
  | 'percent-1'
  | 'compact-number'
  | 'currency-cny'
  | 'currency-usd'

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
  | VisualStackNode
  | VisualSplitNode
  | VisualGridNode
  | VisualMetricNode
  | VisualListNode
  | VisualCalloutNode
  | VisualEvidenceNode
  | VisualPlotNode
  | VisualTableNode

export interface VisualStackNode {
  type: 'stack'
  gap: VisualGap
  children: VisualNode[]
}

export interface VisualSplitNode {
  type: 'split'
  ratio: '1:1' | '2:1' | '3:2'
  gap: VisualGap
  children: [VisualNode, VisualNode]
}

export interface VisualGridNode {
  type: 'grid'
  columns: 2 | 3 | 4 | 'auto'
  gap: VisualGap
  children: VisualNode[]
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

export type VisualDataValue = string | number
export type VisualDatum = Record<string, VisualDataValue>

export interface VisualEncodingChannel {
  field: string
  format?: VisualFormat
}

export interface VisualPlotEncoding {
  category: VisualEncodingChannel
  value: VisualEncodingChannel
  series?: VisualEncodingChannel
  label?: VisualEncodingChannel
}

export interface VisualHighlight {
  field: string
  equals: VisualDataValue
}

export interface VisualPlotNode {
  type: 'plot'
  label?: string
  unit?: string
  mark: 'bar' | 'line'
  orientation: 'horizontal' | 'vertical'
  data: VisualDatum[]
  encoding: VisualPlotEncoding
  highlight?: VisualHighlight
}

export interface VisualTableColumn {
  key: string
  label: string
  type: 'text' | 'number' | 'percent' | 'currency' | 'status' | 'bar'
  format?: VisualFormat
}

export interface VisualTableRow {
  id: string
  values: VisualDatum
  tone: VisualTone
  emphasis: VisualEmphasis
}

export interface VisualTableNode {
  type: 'table'
  label?: string
  mode: 'plain' | 'comparison'
  columns: VisualTableColumn[]
  rows: VisualTableRow[]
}

export type VisualContentNode = Exclude<VisualNode, VisualStackNode | VisualSplitNode | VisualGridNode>

export function isVisualLayoutNode(node: VisualNode): node is VisualStackNode | VisualSplitNode | VisualGridNode {
  return node.type === 'stack' || node.type === 'split' || node.type === 'grid'
}
