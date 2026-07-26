import {VISUAL_SAFETY_LIMITS} from './limits'
import type {
  VisualCalloutNode,
  VisualDataValue,
  VisualDatum,
  VisualDirective,
  VisualEmphasis,
  VisualEncodingChannel,
  VisualEvidenceItem,
  VisualEvidenceNode,
  VisualFallbackNode,
  VisualFlowEdge,
  VisualFlowNode,
  VisualFlowNodeItem,
  VisualFlowStatus,
  VisualFormat,
  VisualGroupNode,
  VisualGroupStrategy,
  VisualHeader,
  VisualListItem,
  VisualListNode,
  VisualMarkdownNode,
  VisualMetricNode,
  VisualNode,
  VisualPlotAnnotation,
  VisualPlotFacet,
  VisualPlotLayer,
  VisualPlotMark,
  VisualPlotEncoding,
  VisualPlotNode,
  VisualPlotScale,
  VisualPlotStack,
  VisualQuadrantLabels,
  VisualSankeyLink,
  VisualSankeyNode,
  VisualSankeyNodeItem,
  VisualSunburstNode,
  VisualChordLink,
  VisualChordNode,
  VisualChordNodeItem,
  VisualCurrency,
  VisualNetworkEdge,
  VisualNetworkNode,
  VisualNetworkNodeItem,
  VisualParallelDimension,
  VisualParallelNode,
  VisualParallelRow,
  VisualHierarchyItem,
  VisualHierarchyNode,
  VisualTableColumn,
  VisualTableCell,
  VisualTableCellState,
  VisualTableNode,
  VisualTableValue,
  VisualTableValues,
  VisualTableRow,
  VisualTimelineItem,
  VisualTimelineNode,
  VisualTone,
  VisualStepItem,
  VisualStepsNode,
} from './types'

interface ParseContext {
  nodeCount: number
}

export function parseVisualDirective(value: unknown): VisualDirective | null {
  if (!isObject(value) || !hasOnlyKeys(value, ['type', 'header', 'footer', 'body'])) {
    return null
  }
  if (value.type !== 'visual') {
    return null
  }
  const header = parseHeader(value.header)
  const footer = optionalString(value.footer)
  if (header === null || footer === null) {
    return null
  }
  const body = parseNode(value.body, 1, {nodeCount: 0})
  if (!body || !containsNonMarkdownNode(body)) {
    return null
  }
  return {
    type: 'visual',
    ...(header ? {header} : {}),
    ...(footer ? {footer} : {}),
    body,
  }
}

function parseHeader(value: unknown): VisualHeader | null | undefined {
  if (value === undefined) {
    return undefined
  }
  if (!isObject(value) || !hasOnlyKeys(value, ['title', 'subtitle'])) {
    return null
  }
  const title = requiredString(value.title)
  const subtitle = optionalString(value.subtitle)
  if (!title || subtitle === null) {
    return null
  }
  return {title, ...(subtitle ? {subtitle} : {})}
}

function parseNode(value: unknown, depth: number, context: ParseContext): VisualNode | null {
  if (!isObject(value) || depth > VISUAL_SAFETY_LIMITS.maxDepth || context.nodeCount >= VISUAL_SAFETY_LIMITS.maxNodes) {
    return null
  }
  context.nodeCount += 1
  switch (value.type) {
    case 'group':
      return parseGroup(value, depth, context)
    case 'metric':
      return parseMetric(value)
    case 'list':
      return parseList(value)
    case 'markdown':
      return parseMarkdown(value)
    case 'callout':
      return parseCallout(value)
    case 'evidence':
      return parseEvidence(value)
    case 'timeline':
      return parseTimeline(value)
    case 'steps':
      return parseSteps(value)
    case 'plot':
      return parsePlot(value)
    case 'flow':
      return parseFlow(value)
    case 'sankey':
      return parseSankey(value)
    case 'sunburst':
      return parseSunburst(value)
    case 'chord':
      return parseChord(value)
    case 'network':
      return parseNetwork(value)
    case 'parallel':
      return parseParallel(value)
    case 'hierarchy':
      return parseHierarchy(value)
    case 'table':
      return parseTable(value)
    default:
      return null
  }
}

function parseGroup(value: JsonObject, depth: number, context: ParseContext): VisualGroupNode | null {
  if (!hasOnlyKeys(value, ['type', 'strategy', 'children'])) {
    return null
  }
  const strategy = parseGroupStrategy(value.strategy)
  const children = parseChildren(value.children, depth, context)
  return strategy && children ? {type: 'group', strategy, children} : null
}

function parseChildren(value: unknown, depth: number, context: ParseContext): VisualNode[] | null {
  if (!Array.isArray(value) || value.length === 0 || value.length > VISUAL_SAFETY_LIMITS.maxChildren) {
    return null
  }
  const children: VisualNode[] = []
  for (const childValue of value) {
    const child = parseNode(childValue, depth + 1, context)
    // Preserve the original slot so one malformed child does not hide its valid siblings.
    children.push(child ?? parseFallbackNode(childValue))
  }
  return children.length > 0 ? children : null
}

function parseFallbackNode(value: unknown): VisualFallbackNode {
  if (!isObject(value)) {
    return {type: 'fallback'}
  }
  const label = optionalString(value.label)
  const title = label || optionalString(value.title)
  return {type: 'fallback', ...(title ? {title} : {})}
}

function parseMetric(value: JsonObject): VisualMetricNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'value', 'unit', 'detail', 'tone', 'emphasis'])) {
    return null
  }
  const label = requiredString(value.label)
  const metricValue = displayString(value.value)
  const unit = optionalString(value.unit)
  const detail = optionalString(value.detail)
  if (!label || !metricValue || unit === null || detail === null) {
    return null
  }
  return {
    type: 'metric',
    label,
    value: metricValue,
    ...(unit ? {unit} : {}),
    ...(detail ? {detail} : {}),
    tone: parseTone(value.tone),
    emphasis: parseEmphasis(value.emphasis),
  }
}

function parseList(value: JsonObject): VisualListNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'marker', 'items'])) {
    return null
  }
  const label = optionalString(value.label)
  const marker = value.marker === 'bullet' || value.marker === 'check' || value.marker === 'rank' || value.marker === 'none'
    ? value.marker
    : 'bullet'
  if (label === null || !Array.isArray(value.items) || value.items.length === 0 || value.items.length > VISUAL_SAFETY_LIMITS.maxListItems) {
    return null
  }
  const items: VisualListItem[] = []
  for (const itemValue of value.items) {
    if (!isObject(itemValue) || !hasOnlyKeys(itemValue, ['label', 'detail', 'value', 'tone'])) {
      return null
    }
    const itemLabel = requiredString(itemValue.label)
    const detail = optionalString(itemValue.detail)
    const itemDisplayValue = optionalDisplayString(itemValue.value)
    if (!itemLabel || detail === null || itemDisplayValue === null) {
      return null
    }
    items.push({
      label: itemLabel,
      ...(detail ? {detail} : {}),
      ...(itemDisplayValue ? {value: itemDisplayValue} : {}),
      tone: parseTone(itemValue.tone),
    })
  }
  return {type: 'list', ...(label ? {label} : {}), marker, items}
}

function parseMarkdown(value: JsonObject): VisualMarkdownNode | null {
  if (!hasOnlyKeys(value, ['type', 'content'])) {
    return null
  }
  const content = requiredString(value.content)
  if (!content || content.length > VISUAL_SAFETY_LIMITS.maxMarkdownLength) {
    return null
  }
  return {type: 'markdown', content}
}

function parseCallout(value: JsonObject): VisualCalloutNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'detail', 'tone'])) {
    return null
  }
  const label = requiredString(value.label)
  const detail = requiredString(value.detail)
  return label && detail ? {type: 'callout', label, detail, tone: parseTone(value.tone)} : null
}

function parseEvidence(value: JsonObject): VisualEvidenceNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'items'])) {
    return null
  }
  const label = optionalString(value.label)
  if (label === null || !Array.isArray(value.items) || value.items.length === 0 || value.items.length > VISUAL_SAFETY_LIMITS.maxEvidenceItems) {
    return null
  }
  const items: VisualEvidenceItem[] = []
  for (const itemValue of value.items) {
    if (!isObject(itemValue) || !hasOnlyKeys(itemValue, ['basis', 'fact', 'interpretation', 'strength'])) {
      return null
    }
    const basis = requiredString(itemValue.basis)
    const fact = requiredString(itemValue.fact)
    const interpretation = optionalString(itemValue.interpretation)
    const strength = parseEvidenceStrength(itemValue.strength)
    if (!basis || !fact || interpretation === null || !strength) {
      return null
    }
    items.push({basis, fact, ...(interpretation ? {interpretation} : {}), strength})
  }
  return {type: 'evidence', ...(label ? {label} : {}), items}
}

function parseTimeline(value: JsonObject): VisualTimelineNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'items'])) {
    return null
  }
  const label = optionalString(value.label)
  const itemValues = value.items
  if (label === null || !Array.isArray(itemValues) || itemValues.length === 0
    || itemValues.length > VISUAL_SAFETY_LIMITS.maxTimelineItems) {
    return null
  }
  const items: VisualTimelineItem[] = []
  for (const itemValue of itemValues) {
    if (!isObject(itemValue) || !hasOnlyKeys(itemValue, ['time', 'title', 'detail', 'tag'])) {
      return null
    }
    const time = requiredString(itemValue.time)
    const title = requiredString(itemValue.title)
    const detail = optionalString(itemValue.detail)
    const tag = optionalString(itemValue.tag)
    if (!time || !title || detail === null || tag === null) {
      return null
    }
    items.push({time, title, ...(detail ? {detail} : {}), ...(tag ? {tag} : {})})
  }
  return {type: 'timeline', ...(label ? {label} : {}), items}
}

function parseSteps(value: JsonObject): VisualStepsNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'current', 'items'])) {
    return null
  }
  const label = optionalString(value.label)
  if (label === null || !Array.isArray(value.items) || value.items.length === 0
    || value.items.length > VISUAL_SAFETY_LIMITS.maxStepItems) {
    return null
  }
  const items: VisualStepItem[] = []
  for (const itemValue of value.items) {
    if (!isObject(itemValue) || !hasOnlyKeys(itemValue, ['title', 'detail', 'status'])) {
      return null
    }
    const title = requiredString(itemValue.title)
    const detail = optionalString(itemValue.detail)
    const status = parseStepStatus(itemValue.status)
    if (!title || detail === null || status === null) {
      return null
    }
    items.push({title, ...(detail ? {detail} : {}), ...(status ? {status} : {})})
  }
  const current = parseCurrentStep(value.current, items.length)
  if (current === null) {
    return null
  }
  return {type: 'steps', ...(label ? {label} : {}), ...(current === undefined ? {} : {current}), items}
}

function parseFlow(value: JsonObject): VisualFlowNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'nodes', 'edges'])) {
    return null
  }
  const label = optionalString(value.label)
  if (label === null || !Array.isArray(value.nodes) || value.nodes.length === 0
    || value.nodes.length > VISUAL_SAFETY_LIMITS.maxFlowNodes || !Array.isArray(value.edges)
    || value.edges.length > VISUAL_SAFETY_LIMITS.maxFlowEdges) {
    return null
  }
  const nodes: VisualFlowNodeItem[] = []
  const nodeLabels = new Set<string>()
  for (const nodeValue of value.nodes) {
    if (!isObject(nodeValue) || !hasOnlyKeys(nodeValue, ['label', 'detail', 'tone', 'start', 'end', 'group', 'outcome', 'status'])) {
      return null
    }
    const nodeLabel = requiredString(nodeValue.label)
    const detail = optionalString(nodeValue.detail)
    const start = optionalFiniteNumber(nodeValue.start)
    const end = optionalFiniteNumber(nodeValue.end)
    const group = optionalString(nodeValue.group)
    const outcome = optionalString(nodeValue.outcome)
    const status = parseFlowStatus(nodeValue.status)
    if (!nodeLabel || detail === null || group === null || outcome === null || start === null || end === null
      || nodeValue.status !== undefined && !status || nodeLabels.has(nodeLabel)
      || start !== undefined && end !== undefined && start > end) {
      return null
    }
    nodeLabels.add(nodeLabel)
    nodes.push({
      label: nodeLabel,
      ...(detail ? {detail} : {}),
      tone: parseTone(nodeValue.tone),
      ...(start !== undefined ? {start} : {}),
      ...(end !== undefined ? {end} : {}),
      ...(group ? {group} : {}),
      ...(outcome ? {outcome} : {}),
      ...(status ? {status} : {}),
    })
  }
  const edges: VisualFlowEdge[] = []
  for (const edgeValue of value.edges) {
    if (!isObject(edgeValue) || !hasOnlyKeys(edgeValue, ['from', 'to', 'label', 'value', 'tone', 'relation'])) {
      return null
    }
    const from = requiredString(edgeValue.from)
    const to = requiredString(edgeValue.to)
    const edgeLabel = optionalString(edgeValue.label)
    const edgeValueNumber = edgeValue.value === undefined ? undefined : finiteNumber(edgeValue.value)
    const relation = parseFlowRelation(edgeValue.relation)
    if (!from || !to || edgeLabel === null || edgeValue.value !== undefined && edgeValueNumber === null
      || edgeValue.relation !== undefined && !relation || !nodeLabels.has(from) || !nodeLabels.has(to)) {
      return null
    }
    const numericValue = edgeValueNumber === null ? undefined : edgeValueNumber
    edges.push({
      from,
      to,
      ...(edgeLabel ? {label: edgeLabel} : {}),
      ...(numericValue === undefined ? {} : {value: numericValue}),
      tone: parseTone(edgeValue.tone),
      ...(relation ? {relation} : {}),
    })
  }
  return {type: 'flow', ...(label ? {label} : {}), nodes, edges}
}

function parseFlowStatus(value: unknown): VisualFlowStatus | undefined {
  return value === 'acquired' || value === 'independent' || value === 'ipo' || value === 'licensed' || value === 'dissolved'
    ? value
    : undefined
}

function parseFlowRelation(value: unknown): VisualFlowEdge['relation'] | undefined {
  return value === 'acquisition' || value === 'sale' || value === 'license' || value === 'partnership' || value === 'other'
    ? value
    : undefined
}

function parseSankey(value: JsonObject): VisualSankeyNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'nodes', 'links'])) {
    return null
  }
  const label = optionalString(value.label)
  if (label === null || !Array.isArray(value.nodes) || value.nodes.length === 0
    || value.nodes.length > VISUAL_SAFETY_LIMITS.maxSankeyNodes || !Array.isArray(value.links)
    || value.links.length === 0 || value.links.length > VISUAL_SAFETY_LIMITS.maxSankeyLinks) {
    return null
  }
  const nodes: VisualSankeyNodeItem[] = []
  const nodeLabels = new Set<string>()
  for (const nodeValue of value.nodes) {
    if (!isObject(nodeValue) || !hasOnlyKeys(nodeValue, ['label', 'detail', 'tone'])) {
      return null
    }
    const nodeLabel = requiredString(nodeValue.label)
    const detail = optionalString(nodeValue.detail)
    if (!nodeLabel || detail === null || nodeLabels.has(nodeLabel)) {
      return null
    }
    nodeLabels.add(nodeLabel)
    nodes.push({label: nodeLabel, ...(detail ? {detail} : {}), tone: parseTone(nodeValue.tone)})
  }
  const links: VisualSankeyLink[] = []
  for (const linkValue of value.links) {
    if (!isObject(linkValue) || !hasOnlyKeys(linkValue, ['source', 'target', 'value', 'label', 'tone'])) {
      return null
    }
    const source = requiredString(linkValue.source)
    const target = requiredString(linkValue.target)
    const numericValue = finiteNumber(linkValue.value)
    const linkLabel = optionalString(linkValue.label)
    if (!source || !target || source === target || numericValue === null || numericValue <= 0
      || linkLabel === null || !nodeLabels.has(source) || !nodeLabels.has(target)) {
      return null
    }
    links.push({
      source,
      target,
      value: numericValue,
      ...(linkLabel ? {label: linkLabel} : {}),
      tone: parseTone(linkValue.tone),
    })
  }
  return {type: 'sankey', ...(label ? {label} : {}), nodes, links}
}

function parseSunburst(value: JsonObject): VisualSunburstNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'root'])) {
    return null
  }
  const label = optionalString(value.label)
  const root = parseHierarchyItem(value.root, 1)
  if (label === null || !root || !root.children || root.children.length === 0) {
    return null
  }
  return {type: 'sunburst', ...(label ? {label} : {}), root}
}

function parseChord(value: JsonObject): VisualChordNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'nodes', 'links'])) {
    return null
  }
  const label = optionalString(value.label)
  if (label === null || !Array.isArray(value.nodes) || value.nodes.length < 2
    || value.nodes.length > VISUAL_SAFETY_LIMITS.maxChordNodes || !Array.isArray(value.links)
    || value.links.length === 0 || value.links.length > VISUAL_SAFETY_LIMITS.maxChordLinks) {
    return null
  }
  const nodes: VisualChordNodeItem[] = []
  const nodeLabels = new Set<string>()
  for (const nodeValue of value.nodes) {
    if (!isObject(nodeValue) || !hasOnlyKeys(nodeValue, ['label', 'tone'])) {
      return null
    }
    const nodeLabel = requiredString(nodeValue.label)
    if (!nodeLabel || nodeLabels.has(nodeLabel)) {
      return null
    }
    nodeLabels.add(nodeLabel)
    nodes.push({label: nodeLabel, tone: parseTone(nodeValue.tone)})
  }
  const links: VisualChordLink[] = []
  for (const linkValue of value.links) {
    if (!isObject(linkValue) || !hasOnlyKeys(linkValue, ['source', 'target', 'value', 'label', 'tone'])) {
      return null
    }
    const source = requiredString(linkValue.source)
    const target = requiredString(linkValue.target)
    const numericValue = finiteNumber(linkValue.value)
    const linkLabel = optionalString(linkValue.label)
    if (!source || !target || numericValue === null || numericValue <= 0 || linkLabel === null
      || !nodeLabels.has(source) || !nodeLabels.has(target)) {
      return null
    }
    links.push({
      source,
      target,
      value: numericValue,
      ...(linkLabel ? {label: linkLabel} : {}),
      tone: parseTone(linkValue.tone),
    })
  }
  return {type: 'chord', ...(label ? {label} : {}), nodes, links}
}

function parseNetwork(value: JsonObject): VisualNetworkNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'nodes', 'edges'])) {
    return null
  }
  const label = optionalString(value.label)
  if (label === null || !Array.isArray(value.nodes) || value.nodes.length === 0
    || value.nodes.length > VISUAL_SAFETY_LIMITS.maxNetworkNodes || !Array.isArray(value.edges)
    || value.edges.length > VISUAL_SAFETY_LIMITS.maxNetworkEdges) {
    return null
  }
  const nodes: VisualNetworkNodeItem[] = []
  const nodeLabels = new Set<string>()
  for (const nodeValue of value.nodes) {
    if (!isObject(nodeValue) || !hasOnlyKeys(nodeValue, ['label', 'detail', 'tone'])) {
      return null
    }
    const nodeLabel = requiredString(nodeValue.label)
    const detail = optionalString(nodeValue.detail)
    if (!nodeLabel || detail === null || nodeLabels.has(nodeLabel)) {
      return null
    }
    nodeLabels.add(nodeLabel)
    nodes.push({label: nodeLabel, ...(detail ? {detail} : {}), tone: parseTone(nodeValue.tone)})
  }
  const edges: VisualNetworkEdge[] = []
  for (const edgeValue of value.edges) {
    if (!isObject(edgeValue) || !hasOnlyKeys(edgeValue, ['from', 'to', 'value', 'label', 'tone'])) {
      return null
    }
    const from = requiredString(edgeValue.from)
    const to = requiredString(edgeValue.to)
    const numericValue = edgeValue.value === undefined ? undefined : finiteNumber(edgeValue.value)
    const edgeLabel = optionalString(edgeValue.label)
    if (!from || !to || from === to || edgeLabel === null || edgeValue.value !== undefined && numericValue === null
      || numericValue !== null && numericValue !== undefined && numericValue < 0
      || !nodeLabels.has(from) || !nodeLabels.has(to)) {
      return null
    }
    const value = numericValue === null ? undefined : numericValue
    edges.push({
      from,
      to,
      ...(value === undefined ? {} : {value}),
      ...(edgeLabel ? {label: edgeLabel} : {}),
      tone: parseTone(edgeValue.tone),
    })
  }
  return {type: 'network', ...(label ? {label} : {}), nodes, edges}
}

function parseParallel(value: JsonObject): VisualParallelNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'dimensions', 'rows'])) {
    return null
  }
  const label = optionalString(value.label)
  if (label === null || !Array.isArray(value.dimensions) || value.dimensions.length < 2
    || value.dimensions.length > VISUAL_SAFETY_LIMITS.maxParallelDimensions || !Array.isArray(value.rows)
    || value.rows.length === 0 || value.rows.length > VISUAL_SAFETY_LIMITS.maxParallelRows) {
    return null
  }
  const dimensions: VisualParallelDimension[] = []
  const dimensionKeys = new Set<string>()
  for (const dimensionValue of value.dimensions) {
    if (!isObject(dimensionValue) || !hasOnlyKeys(dimensionValue, ['key', 'label', 'format', 'currency'])) {
      return null
    }
    const key = requiredString(dimensionValue.key)
    const dimensionLabel = requiredString(dimensionValue.label)
    const format = parseFormat(dimensionValue.format)
    const currency = parseCurrency(dimensionValue.currency)
    if (!key || !dimensionLabel || format === null || currency === null
      || currency !== undefined && format !== 'currency' || dimensionKeys.has(key)) {
      return null
    }
    dimensionKeys.add(key)
    dimensions.push({
      key,
      label: dimensionLabel,
      ...(format ? {format} : {}),
      ...(currency ? {currency} : {}),
    })
  }
  const rows: VisualParallelRow[] = []
  const rowLabels = new Set<string>()
  for (const rowValue of value.rows) {
    if (!isObject(rowValue) || !hasOnlyKeys(rowValue, ['label', 'detail', 'tone', 'values'])) {
      return null
    }
    const rowLabel = requiredString(rowValue.label)
    const detail = optionalString(rowValue.detail)
    if (!rowLabel || detail === null || rowLabels.has(rowLabel)) {
      return null
    }
    const values = parseParallelValues(rowValue.values, dimensions, dimensionKeys)
    if (!values) {
      return null
    }
    rowLabels.add(rowLabel)
    rows.push({label: rowLabel, ...(detail ? {detail} : {}), tone: parseTone(rowValue.tone), values})
  }
  return {type: 'parallel', ...(label ? {label} : {}), dimensions, rows}
}

function parseParallelValues(
  value: unknown,
  dimensions: VisualParallelDimension[],
  dimensionKeys: Set<string>,
): Record<string, number> | null {
  if (Array.isArray(value)) {
    if (value.length !== dimensions.length) {
      return null
    }
    const values: Record<string, number> = {}
    dimensions.forEach((dimension, index) => {
      const parsedValue = finiteNumber(value[index])
      if (parsedValue !== null) {
        values[dimension.key] = parsedValue
      }
    })
    return Object.keys(values).length === dimensions.length ? values : null
  }
  if (!isObject(value)) {
    return null
  }
  const values: Record<string, number> = {}
  for (const [key, numericValue] of Object.entries(value)) {
    const parsedValue = finiteNumber(numericValue)
    if (!dimensionKeys.has(key) || parsedValue === null) {
      return null
    }
    values[key] = parsedValue
  }
  return Object.keys(values).length === dimensions.length ? values : null
}

function parseHierarchy(value: JsonObject): VisualHierarchyNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'root'])) {
    return null
  }
  const label = optionalString(value.label)
  const root = parseHierarchyItem(value.root, 1)
  return label !== null && root ? {type: 'hierarchy', ...(label ? {label} : {}), root} : null
}

function parseHierarchyItem(value: unknown, depth: number): VisualHierarchyItem | null {
  if (!isObject(value) || depth > VISUAL_SAFETY_LIMITS.maxHierarchyDepth
    || !hasOnlyKeys(value, ['label', 'detail', 'value', 'tone', 'children'])) {
    return null
  }
  const label = requiredString(value.label)
  const detail = optionalString(value.detail)
  const itemValue = value.value === undefined ? undefined : finiteNumber(value.value)
  if (!label || detail === null || value.value !== undefined && itemValue === null) {
    return null
  }
  const numericValue = itemValue === null ? undefined : itemValue
  if (value.children === undefined) {
    return {label, ...(detail ? {detail} : {}), ...(numericValue === undefined ? {} : {value: numericValue}), tone: parseTone(value.tone)}
  }
  if (!Array.isArray(value.children) || value.children.length === 0
    || value.children.length > VISUAL_SAFETY_LIMITS.maxHierarchyChildren) {
    return null
  }
  const children: VisualHierarchyItem[] = []
  const childLabels = new Set<string>()
  for (const childValue of value.children) {
    const child = parseHierarchyItem(childValue, depth + 1)
    if (!child || childLabels.has(child.label)) {
      return null
    }
    childLabels.add(child.label)
    children.push(child)
  }
  return {label, ...(detail ? {detail} : {}), ...(numericValue === undefined ? {} : {value: numericValue}), tone: parseTone(value.tone), children}
}

function parsePlot(value: JsonObject): VisualPlotNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'unit', 'mark', 'data', 'encoding', 'quadrantLabels', 'annotations', 'scale', 'stack', 'facet', 'layers'])) {
    return null
  }
  const label = optionalString(value.label)
  const unit = optionalString(value.unit)
  const mark = parsePlotMark(value.mark)
  const data = parseData(value.data, VISUAL_SAFETY_LIMITS.maxPlotDataPoints)
  const encoding = parsePlotEncoding(value.encoding)
  const quadrantLabels = value.quadrantLabels === undefined ? undefined : parseQuadrantLabels(value.quadrantLabels)
  const annotations = parsePlotAnnotations(value.annotations)
  const scale = parsePlotScale(value.scale)
  const stack = parsePlotStack(value.stack)
  const facet = value.facet === undefined ? undefined : parsePlotFacet(value.facet)
  const layers = value.layers === undefined ? undefined : parsePlotLayers(value.layers)
  if (label === null || unit === null || !mark || !data || !encoding
    || value.quadrantLabels !== undefined && !quadrantLabels || !annotations || !scale || !stack
    || value.facet !== undefined && !facet || value.layers !== undefined && !layers) {
    return null
  }
  if (quadrantLabels && mark !== 'quadrant') {
    return null
  }
  if (!validatePlotFields(data, encoding, mark) || !validatePlotAnnotations(annotations, data, encoding)
    || layers && !validatePlotLayers(data, layers) || scale === 'log' && !validateLogScaleData(data, encoding)
    || facet && data.some((datum) => datum[facet.field] === undefined)
    || stack === 'percent' && mark !== 'stacked-bar' && !layers?.some((layer) => layer.mark === 'stacked-bar')) {
    return null
  }
  return {
    type: 'plot',
    ...(label ? {label} : {}),
    ...(unit ? {unit} : {}),
    mark,
    orientation: plotOrientation(mark, data, encoding),
    data,
    encoding,
    ...(quadrantLabels ? {quadrantLabels} : {}),
    annotations,
    scale,
    stack,
    ...(facet ? {facet} : {}),
    ...(layers ? {layers} : {}),
  }
}

function parsePlotScale(value: unknown): VisualPlotScale | null {
  if (value === undefined || value === 'linear') {
    return 'linear'
  }
  return value === 'log' ? 'log' : null
}

function parsePlotStack(value: unknown): VisualPlotStack | null {
  if (value === undefined || value === 'absolute') {
    return 'absolute'
  }
  return value === 'percent' ? 'percent' : null
}

function parsePlotFacet(value: unknown): VisualPlotFacet | null {
  if (!isObject(value) || !hasOnlyKeys(value, ['field', 'shared'])) {
    return null
  }
  const field = requiredString(value.field)
  const shared = value.shared === undefined ? true : value.shared === true ? true : value.shared === false ? false : null
  return field && shared !== null ? {field, shared} : null
}

function parsePlotLayers(value: unknown): VisualPlotLayer[] | null {
  if (!Array.isArray(value) || value.length === 0 || value.length > VISUAL_SAFETY_LIMITS.maxPlotLayers) {
    return null
  }
  const layers: VisualPlotLayer[] = []
  for (const layerValue of value) {
    if (!isObject(layerValue) || !hasOnlyKeys(layerValue, ['mark', 'y', 'label', 'low', 'high', 'target'])) {
      return null
    }
    const mark = parsePlotMark(layerValue.mark)
    const yChannel = parseEncodingChannel(layerValue.y)
    const label = layerValue.label === undefined ? undefined : parseEncodingChannel(layerValue.label)
    const low = layerValue.low === undefined ? undefined : parseEncodingChannel(layerValue.low)
    const high = layerValue.high === undefined ? undefined : parseEncodingChannel(layerValue.high)
    const target = layerValue.target === undefined ? undefined : parseEncodingChannel(layerValue.target)
    if (!mark || !yChannel || layerValue.label !== undefined && !label || layerValue.low !== undefined && !low
      || layerValue.high !== undefined && !high || layerValue.target !== undefined && !target) {
      return null
    }
    layers.push({
      mark,
      y: yChannel,
      ...(label ? {label} : {}),
      ...(low ? {low} : {}),
      ...(high ? {high} : {}),
      ...(target ? {target} : {}),
    })
  }
  return layers
}

function validatePlotLayers(data: VisualDatum[], layers: VisualPlotLayer[]): boolean {
  return layers.every((layer) => {
    const fields = [layer.y.field, layer.label?.field, layer.low?.field, layer.high?.field, layer.target?.field]
      .filter((field): field is string => Boolean(field))
    return data.every((datum) => fields.every((field) => datum[field] !== undefined)
      && [layer.y, layer.low, layer.high, layer.target].filter(Boolean)
        .every((channel) => typeof datum[(channel as {field: string}).field] === 'number'))
  })
}

function validateLogScaleData(data: VisualDatum[], encoding: VisualPlotEncoding): boolean {
  const valueFields = [encoding.y.field, encoding.low?.field, encoding.high?.field]
    .filter((field): field is string => Boolean(field))
  return data.every((datum) => valueFields.every((field) => {
    const value = datum[field]
    return typeof value === 'number' && value > 0
  }))
}

function parsePlotEncoding(value: unknown): VisualPlotEncoding | null {
  if (!isObject(value) || !hasOnlyKeys(value, [
    'x', 'y', 'series', 'label', 'size', 'low', 'high', 'q1', 'q3', 'target',
  ])) {
    return null
  }
  const x = parseEncodingChannel(value.x)
  const y = parseEncodingChannel(value.y)
  const series = value.series === undefined ? undefined : parseEncodingChannel(value.series)
  const label = value.label === undefined ? undefined : parseEncodingChannel(value.label)
  const size = value.size === undefined ? undefined : parseEncodingChannel(value.size)
  const low = value.low === undefined ? undefined : parseEncodingChannel(value.low)
  const high = value.high === undefined ? undefined : parseEncodingChannel(value.high)
  const q1 = value.q1 === undefined ? undefined : parseEncodingChannel(value.q1)
  const q3 = value.q3 === undefined ? undefined : parseEncodingChannel(value.q3)
  const target = value.target === undefined ? undefined : parseEncodingChannel(value.target)
  if (!x || !y || value.series !== undefined && !series || value.label !== undefined && !label
    || value.size !== undefined && !size || value.low !== undefined && !low || value.high !== undefined && !high
    || value.q1 !== undefined && !q1 || value.q3 !== undefined && !q3 || value.target !== undefined && !target) {
    return null
  }
  return {
    x,
    y,
    ...(series ? {series} : {}),
    ...(label ? {label} : {}),
    ...(size ? {size} : {}),
    ...(low ? {low} : {}),
    ...(high ? {high} : {}),
    ...(q1 ? {q1} : {}),
    ...(q3 ? {q3} : {}),
    ...(target ? {target} : {}),
  }
}

function parseEncodingChannel(value: unknown): VisualEncodingChannel | null {
  if (!isObject(value) || !hasOnlyKeys(value, ['field', 'format', 'currency', 'label'])) {
    return null
  }
  const field = requiredString(value.field)
  const format = parseFormat(value.format)
  const currency = parseCurrency(value.currency)
  const label = optionalString(value.label)
  if (!field || format === null || currency === null || label === null
    || currency !== undefined && format !== 'currency') {
    return null
  }
  return {
    field,
    ...(format ? {format} : {}),
    ...(currency ? {currency} : {}),
    ...(label ? {label} : {}),
  }
}

function parseQuadrantLabels(value: unknown): VisualQuadrantLabels | null {
  if (!isObject(value) || !hasOnlyKeys(value, ['topLeft', 'topRight', 'bottomLeft', 'bottomRight'])) {
    return null
  }
  const topLeft = requiredString(value.topLeft)
  const topRight = requiredString(value.topRight)
  const bottomLeft = requiredString(value.bottomLeft)
  const bottomRight = requiredString(value.bottomRight)
  return topLeft && topRight && bottomLeft && bottomRight
    ? {topLeft, topRight, bottomLeft, bottomRight}
    : null
}

function parsePlotAnnotations(value: unknown): VisualPlotAnnotation[] | null {
  if (value === undefined) {
    return []
  }
  if (!Array.isArray(value) || value.length === 0 || value.length > VISUAL_SAFETY_LIMITS.maxPlotAnnotations) {
    return null
  }
  const annotations: VisualPlotAnnotation[] = []
  for (const annotationValue of value) {
    const annotation = parsePlotAnnotation(annotationValue)
    if (!annotation) {
      return null
    }
    annotations.push(annotation)
  }
  return annotations
}

function parsePlotAnnotation(value: unknown): VisualPlotAnnotation | null {
  if (!isObject(value)) {
    return null
  }
  const label = optionalString(value.label)
  const tone = parseAnnotationTone(value.tone)
  if (label === null || !tone) {
    return null
  }
  const common = {...(label ? {label} : {}), tone}
  switch (value.type) {
    case 'point': {
      if (!hasOnlyKeys(value, ['type', 'x', 'series', 'label', 'tone'])) {
        return null
      }
      const x = parseDataValue(value.x)
      const series = value.series === undefined ? undefined : parseDataValue(value.series)
      return x !== null && series !== null
        ? {type: 'point', x, ...(series === undefined ? {} : {series}), ...common}
        : null
    }
    case 'reference-line': {
      if (!hasOnlyKeys(value, ['type', 'value', 'label', 'tone'])) {
        return null
      }
      const referenceValue = finiteNumber(value.value)
      return referenceValue === null ? null : {type: 'reference-line', value: referenceValue, ...common}
    }
    case 'range': {
      if (!hasOnlyKeys(value, ['type', 'from', 'to', 'label', 'tone'])) {
        return null
      }
      const from = finiteNumber(value.from)
      const to = finiteNumber(value.to)
      return from !== null && to !== null && from < to ? {type: 'range', from, to, ...common} : null
    }
    case 'event': {
      if (!hasOnlyKeys(value, ['type', 'x', 'label', 'tone'])) {
        return null
      }
      const x = parseDataValue(value.x)
      return x === null ? null : {type: 'event', x, ...common}
    }
    default:
      return null
  }
}

function parsePlotMark(value: unknown): VisualPlotMark | null {
  return value === 'bar' || value === 'stacked-bar' || value === 'line' || value === 'area'
    || value === 'band-line' || value === 'scatter' || value === 'bubble' || value === 'pie'
    || value === 'donut' || value === 'waterfall' || value === 'range-bar' || value === 'dumbbell'
    || value === 'slope' || value === 'lollipop' || value === 'bullet' || value === 'histogram'
    || value === 'box' || value === 'heatmap' || value === 'quadrant' || value === 'funnel' || value === 'radar'
    ? value
    : null
}

function parseTable(value: JsonObject): VisualTableNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'mode', 'columns', 'rows'])) {
    return null
  }
  const label = optionalString(value.label)
  const mode = value.mode === 'plain' || value.mode === 'comparison' ? value.mode : 'plain'
  if (label === null || !Array.isArray(value.columns) || value.columns.length === 0 || value.columns.length > VISUAL_SAFETY_LIMITS.maxTableColumns) {
    return null
  }
  const columns: VisualTableColumn[] = []
  for (const columnValue of value.columns) {
    const column = parseTableColumn(columnValue)
    if (!column || columns.some((item) => item.key === column.key)) {
      return null
    }
    columns.push(column)
  }
  if (!Array.isArray(value.rows) || value.rows.length === 0 || value.rows.length > VISUAL_SAFETY_LIMITS.maxTableRows) {
    return null
  }
  const rows: VisualTableRow[] = []
  const columnKeys = new Set(columns.map((column) => column.key))
  for (const rowValue of value.rows) {
    if (!isObject(rowValue) || !hasOnlyKeys(rowValue, ['values', 'tone', 'emphasis', 'kind', 'group', 'note'])) {
      return null
    }
    const values = parseTableValues(rowValue.values, columns)
    const kind = parseTableRowKind(rowValue.kind)
    const group = optionalString(rowValue.group)
    const note = optionalString(rowValue.note)
    if (!values || !kind || group === null || note === null || Object.keys(values).some((key) => !columnKeys.has(key))) {
      return null
    }
    rows.push({
      values,
      tone: parseTone(rowValue.tone),
      emphasis: parseEmphasis(rowValue.emphasis),
      kind,
      ...(group ? {group} : {}),
      ...(note ? {note} : {}),
    })
  }
  return {type: 'table', ...(label ? {label} : {}), mode, columns, rows}
}

function parseTableColumn(value: unknown): VisualTableColumn | null {
  if (!isObject(value) || !hasOnlyKeys(value, ['key', 'label', 'type', 'format', 'currency', 'group'])) {
    return null
  }
  const key = requiredString(value.key)
  const label = requiredString(value.label)
  const group = optionalString(value.group)
  const type = value.type === 'text' || value.type === 'number' || value.type === 'percent'
    || value.type === 'currency' || value.type === 'status' || value.type === 'bar'
    || value.type === 'sparkline' || value.type === 'heatmap' || value.type === 'delta' || value.type === 'rank'
    ? value.type
    : null
  const format = parseFormat(value.format)
  const currency = parseCurrency(value.currency)
  const currencySemantic = type === 'currency' || format === 'currency'
  if (!key || !label || !type || format === null || currency === null || group === null
    || currency !== undefined && !currencySemantic) {
    return null
  }
  return {
    key,
    label,
    type,
    ...(format ? {format} : {}),
    ...(currency ? {currency} : {}),
    ...(group ? {group} : {}),
  }
}

function parseTableRowKind(value: unknown): VisualTableRow['kind'] | null {
  return value === undefined || value === 'data' ? 'data' : value === 'subtotal' || value === 'total' ? value : null
}

function parseTableValues(value: unknown, columns: VisualTableColumn[]): VisualTableValues | null {
  if (Array.isArray(value)) {
    if (value.length !== columns.length) {
      return null
    }
    const values: VisualTableValues = {}
    columns.forEach((column, index) => {
      const tableValue = parseTableValue(value[index])
      if (tableValue !== null && isTableValueAllowed(column.type, tableValue)) {
        values[column.key] = tableValue
      }
    })
    return Object.keys(values).length === columns.length ? values : null
  }
  if (!isObject(value)) {
    return null
  }
  const values: VisualTableValues = {}
  const columnMap = new Map(columns.map((column) => [column.key, column]))
  for (const [key, entryValue] of Object.entries(value)) {
    const column = columnMap.get(key)
    const tableValue = parseTableValue(entryValue)
    if (!column || tableValue === null || !isTableValueAllowed(column.type, tableValue)) {
      return null
    }
    values[key] = tableValue
  }
  return values
}

function parseTableValue(value: unknown): VisualTableValue | null {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null
  }
  if (typeof value === 'string') {
    return requiredString(value)
  }
  if (Array.isArray(value) && value.length > 0 && value.length <= VISUAL_SAFETY_LIMITS.maxTableSparklinePoints
    && value.every((entry) => finiteNumber(entry) !== null)) {
    return value as number[]
  }
  if (isObject(value)) {
    return parseTableCell(value)
  }
  return null
}

function parseTableCell(value: JsonObject): VisualTableCell | null {
  if (!hasOnlyKeys(value, ['value', 'state', 'detail', 'tone'])) {
    return null
  }
  const cellValue = parseDataValue(value.value)
  const state = value.state === undefined ? undefined : parseTableCellState(value.state)
  const detail = optionalString(value.detail)
  if (cellValue === null || value.state !== undefined && !state || detail === null) {
    return null
  }
  return {
    value: cellValue,
    ...(state ? {state} : {}),
    ...(detail ? {detail} : {}),
    ...(value.tone !== undefined ? {tone: parseTone(value.tone)} : {}),
  }
}

function parseTableCellState(value: unknown): VisualTableCellState | null {
  return value === 'hit' || value === 'open' || value === 'empty' || value === 'rejected' ? value : null
}

function isTableValueAllowed(type: VisualTableColumn['type'], value: VisualTableValue): boolean {
  if (type === 'sparkline') {
    return Array.isArray(value)
  }
  if (Array.isArray(value)) {
    return false
  }
  if (typeof value === 'object') {
    return true
  }
  return true
}

function parseData(value: unknown, maxRows: number): VisualDatum[] | null {
  if (!Array.isArray(value) || value.length === 0 || value.length > maxRows) {
    return null
  }
  const data: VisualDatum[] = []
  for (const datumValue of value) {
    const datum = parseDatum(datumValue)
    if (!datum) {
      return null
    }
    data.push(datum)
  }
  return data
}

function parseDatum(value: unknown): VisualDatum | null {
  if (!isObject(value)) {
    return null
  }
  const entries = Object.entries(value)
  if (entries.length === 0 || entries.length > VISUAL_SAFETY_LIMITS.maxPlotFields) {
    return null
  }
  const datum: VisualDatum = {}
  for (const [key, entryValue] of entries) {
    if (!requiredString(key)) {
      return null
    }
    const dataValue = parseDataValue(entryValue)
    if (dataValue === null) {
      return null
    }
    datum[key] = dataValue
  }
  return datum
}

function validatePlotFields(data: VisualDatum[], encoding: VisualPlotEncoding, mark: VisualPlotMark): boolean {
  const requiredFields = [encoding.x.field, encoding.y.field]
  const optionalNumericChannels = [encoding.size, encoding.low, encoding.high, encoding.q1, encoding.q3, encoding.target]
  const numericFields = [encoding.y.field]
  if (encoding.series) {
    requiredFields.push(encoding.series.field)
  }
  if (encoding.label) {
    requiredFields.push(encoding.label.field)
  }
  for (const channel of optionalNumericChannels) {
    if (channel) {
      requiredFields.push(channel.field)
      numericFields.push(channel.field)
    }
  }
  if (mark === 'band-line' || mark === 'range-bar') {
    if (!encoding.low || !encoding.high) {
      return false
    }
  }
  if (mark === 'range-bar') {
    const lowField = encoding.low!.field
    const highField = encoding.high!.field
    if (data.some((datum) => {
      const low = datum[lowField]
      const high = datum[highField]
      return typeof low !== 'number' || typeof high !== 'number' || low > high
    })) {
      return false
    }
  }
  if (mark === 'waterfall' && data.some((datum) => datum.role !== undefined
    && datum.role !== 'start' && datum.role !== 'delta' && datum.role !== 'total')) {
    return false
  }
  if (mark === 'box' && (!encoding.low || !encoding.q1 || !encoding.q3 || !encoding.high)) {
    return false
  }
  if (mark === 'bubble' && !encoding.size) {
    return false
  }
  if (mark === 'bullet' && !encoding.target) {
    return false
  }
  if (mark === 'heatmap' && !encoding.series) {
    return false
  }
  if (mark === 'radar' && !encoding.series) {
    return false
  }
  if (mark === 'radar' && encoding.series) {
    const categories = new Set(data.map((datum) => String(datum[encoding.x.field])))
    const seriesCategories = new Map<string, Set<string>>()
    const seriesCounts = new Map<string, number>()
    for (const datum of data) {
      const series = String(datum[encoding.series.field])
      const seriesSet = seriesCategories.get(series) ?? new Set<string>()
      seriesSet.add(String(datum[encoding.x.field]))
      seriesCategories.set(series, seriesSet)
      seriesCounts.set(series, (seriesCounts.get(series) ?? 0) + 1)
    }
    if (Array.from(seriesCategories.entries()).some(([series, seriesSet]) => seriesSet.size !== categories.size
      || seriesCounts.get(series) !== categories.size)) {
      return false
    }
  }
  if (mark === 'scatter' || mark === 'bubble' || mark === 'quadrant') {
    if (data.some((datum) => typeof datum[encoding.x.field] !== 'number')) {
      return false
    }
  }
  if (mark === 'dumbbell' || mark === 'slope') {
    if (!encoding.series) {
      return false
    }
    const categoryValues = new Map<string, Set<string>>()
    const categoryCounts = new Map<string, number>()
    for (const datum of data) {
      const category = String(datum[encoding.x.field])
      const series = String(datum[encoding.series.field])
      const seriesSet = categoryValues.get(category) ?? new Set<string>()
      seriesSet.add(series)
      categoryValues.set(category, seriesSet)
      categoryCounts.set(category, (categoryCounts.get(category) ?? 0) + 1)
    }
    if (Array.from(categoryValues.entries()).some(([category, seriesSet]) => seriesSet.size !== 2
      || categoryCounts.get(category) !== 2)) {
      return false
    }
  }
  return data.every((datum) => requiredFields.every((field) => datum[field] !== undefined)
    && numericFields.every((field) => typeof datum[field] === 'number'))
}

function validatePlotAnnotations(
  annotations: VisualPlotAnnotation[],
  data: VisualDatum[],
  encoding: VisualPlotEncoding,
): boolean {
  const categoryField = encoding.x.field
  const seriesField = encoding.series?.field
  return annotations.every((annotation) => {
    if (annotation.type === 'event') {
      return data.some((datum) => valuesEqual(datum[categoryField], annotation.x))
    }
    if (annotation.type !== 'point') {
      return true
    }
    const requiresSeries = seriesField !== undefined
    const hasSeries = annotation.series !== undefined
    if (requiresSeries !== hasSeries) {
      return false
    }
    const matchingRows = data.filter((datum) => valuesEqual(datum[categoryField], annotation.x)
      && (seriesField === undefined || valuesEqual(datum[seriesField], annotation.series!)))
    return matchingRows.length === 1
  })
}

function plotOrientation(
  mark: VisualPlotNode['mark'],
  data: VisualDatum[],
  encoding: VisualPlotEncoding,
): VisualPlotNode['orientation'] {
  if (mark === 'line' || mark === 'area' || mark === 'band-line' || mark === 'scatter'
    || mark === 'bubble' || mark === 'pie' || mark === 'donut' || mark === 'histogram'
    || mark === 'box' || mark === 'heatmap' || mark === 'quadrant' || mark === 'radar') {
    return 'vertical'
  }
  const hasLongCategory = data.some((datum) => String(datum[encoding.x.field]).length > 12)
  return data.length > 4 || hasLongCategory ? 'horizontal' : 'vertical'
}

function parseGroupStrategy(value: unknown): VisualGroupStrategy | null {
  if (value === undefined) {
    return 'auto'
  }
  return value === 'auto' || value === 'flow' || value === 'compare' || value === 'focus' || value === 'matrix'
    ? value
    : null
}

function containsNonMarkdownNode(node: VisualNode): boolean {
  if (node.type === 'markdown') {
    return false
  }
  if (node.type !== 'group') {
    return true
  }
  return node.children.some((child) => containsNonMarkdownNode(child))
}

function parseTone(value: unknown): VisualTone {
  return value === 'primary' || value === 'info' || value === 'success' || value === 'warning' || value === 'danger'
    ? value
    : 'neutral'
}

function parseAnnotationTone(value: unknown): VisualTone | null {
  if (value === undefined) {
    return 'primary'
  }
  return value === 'neutral' || value === 'primary' || value === 'info' || value === 'success'
    || value === 'warning' || value === 'danger' ? value : null
}

function parseEmphasis(value: unknown): VisualEmphasis {
  return value === 'strong' ? 'strong' : 'normal'
}

function parseEvidenceStrength(value: unknown): VisualEvidenceItem['strength'] | null {
  return value === 'strong' || value === 'moderate' || value === 'weak' || value === 'open'
    ? value
    : null
}

function parseStepStatus(value: unknown): VisualStepItem['status'] | null {
  if (value === undefined) {
    return undefined
  }
  return value === 'done' || value === 'active' || value === 'pending' ? value : null
}

function parseCurrentStep(value: unknown, itemCount: number): number | null | undefined {
  if (value === undefined) {
    return undefined
  }
  return typeof value === 'number' && Number.isInteger(value) && value >= 0 && value < itemCount
    ? value
    : null
}

function parseFormat(value: unknown): VisualFormat | null | undefined {
  if (value === undefined) {
    return undefined
  }
  return value === 'number' || value === 'percent' || value === 'compact' || value === 'currency'
    ? value
    : null
}

function parseCurrency(value: unknown): VisualCurrency | null | undefined {
  if (value === undefined) {
    return undefined
  }
  return value === 'CNY' || value === 'USD' ? value : null
}

function parseDataValue(value: unknown): VisualDataValue | null {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null
  }
  return requiredString(value)
}

function finiteNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null
}

function optionalFiniteNumber(value: unknown): number | null | undefined {
  return value === undefined ? undefined : finiteNumber(value)
}

function valuesEqual(left: VisualDataValue | undefined, right: VisualDataValue): boolean {
  return typeof left === typeof right && left === right
}

function requiredString(value: unknown): string | null {
  if (typeof value !== 'string') {
    return null
  }
  const normalized = value.trim()
  return normalized.length > 0 ? normalized : null
}

function optionalString(value: unknown): string | null | undefined {
  return value === undefined ? undefined : requiredString(value)
}

function displayString(value: unknown): string | null {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? String(value) : null
  }
  return requiredString(value)
}

function optionalDisplayString(value: unknown): string | null | undefined {
  return value === undefined ? undefined : displayString(value)
}

function hasOnlyKeys(value: JsonObject, allowedKeys: readonly string[]): boolean {
  const allowed = new Set(allowedKeys)
  return Object.keys(value).every((key) => allowed.has(key))
}

function isObject(value: unknown): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

type JsonObject = Record<string, unknown>
