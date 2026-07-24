import {VISUAL_LIMITS} from './limits'
import type {
  VisualCalloutNode,
  VisualDataValue,
  VisualDatum,
  VisualDirective,
  VisualEmphasis,
  VisualEncodingChannel,
  VisualEvidenceItem,
  VisualEvidenceNode,
  VisualFormat,
  VisualGap,
  VisualGridNode,
  VisualHeader,
  VisualHighlight,
  VisualListItem,
  VisualListNode,
  VisualMetricNode,
  VisualNode,
  VisualPlotEncoding,
  VisualPlotNode,
  VisualSplitNode,
  VisualStackNode,
  VisualTableColumn,
  VisualTableNode,
  VisualTableRow,
  VisualTone,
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
  const footer = optionalString(value.footer, VISUAL_LIMITS.footerLength)
  if (header === null || footer === null) {
    return null
  }
  const body = parseNode(value.body, 1, {nodeCount: 0})
  if (!body) {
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
  const title = requiredString(value.title, VISUAL_LIMITS.headerTitleLength)
  const subtitle = optionalString(value.subtitle, VISUAL_LIMITS.headerSubtitleLength)
  if (!title || subtitle === null) {
    return null
  }
  return {title, ...(subtitle ? {subtitle} : {})}
}

function parseNode(value: unknown, depth: number, context: ParseContext): VisualNode | null {
  if (!isObject(value) || depth > VISUAL_LIMITS.maxDepth || context.nodeCount >= VISUAL_LIMITS.maxNodes) {
    return null
  }
  context.nodeCount += 1
  switch (value.type) {
    case 'stack':
      return parseStack(value, depth, context)
    case 'split':
      return parseSplit(value, depth, context)
    case 'grid':
      return parseGrid(value, depth, context)
    case 'metric':
      return parseMetric(value)
    case 'list':
      return parseList(value)
    case 'callout':
      return parseCallout(value)
    case 'evidence':
      return parseEvidence(value)
    case 'plot':
      return parsePlot(value)
    case 'table':
      return parseTable(value)
    default:
      return null
  }
}

function parseStack(value: JsonObject, depth: number, context: ParseContext): VisualStackNode | null {
  if (!hasOnlyKeys(value, ['type', 'gap', 'children'])) {
    return null
  }
  const gap = parseGap(value.gap)
  const children = parseChildren(value.children, depth, context)
  return gap && children ? {type: 'stack', gap, children} : null
}

function parseSplit(value: JsonObject, depth: number, context: ParseContext): VisualSplitNode | null {
  if (!hasOnlyKeys(value, ['type', 'ratio', 'gap', 'children'])) {
    return null
  }
  const gap = parseGap(value.gap)
  const ratio = value.ratio === '1:1' || value.ratio === '2:1' || value.ratio === '3:2'
    ? value.ratio
    : null
  const children = parseChildren(value.children, depth, context)
  if (!gap || !ratio || !children || children.length !== 2) {
    return null
  }
  return {type: 'split', ratio, gap, children: [children[0], children[1]]}
}

function parseGrid(value: JsonObject, depth: number, context: ParseContext): VisualGridNode | null {
  if (!hasOnlyKeys(value, ['type', 'columns', 'gap', 'children'])) {
    return null
  }
  const gap = parseGap(value.gap)
  const columns = value.columns === 2 || value.columns === 3 || value.columns === 4 || value.columns === 'auto'
    ? value.columns
    : null
  const children = parseChildren(value.children, depth, context)
  return gap && columns && children ? {type: 'grid', columns, gap, children} : null
}

function parseChildren(value: unknown, depth: number, context: ParseContext): VisualNode[] | null {
  if (!Array.isArray(value) || value.length === 0 || value.length > VISUAL_LIMITS.maxChildren) {
    return null
  }
  const children: VisualNode[] = []
  for (const childValue of value) {
    const child = parseNode(childValue, depth + 1, context)
    if (!child) {
      return null
    }
    children.push(child)
  }
  return children
}

function parseMetric(value: JsonObject): VisualMetricNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'value', 'unit', 'detail', 'tone', 'emphasis'])) {
    return null
  }
  const label = requiredString(value.label, VISUAL_LIMITS.labelLength)
  const metricValue = displayString(value.value, VISUAL_LIMITS.labelLength)
  const unit = optionalString(value.unit, VISUAL_LIMITS.fieldLength)
  const detail = optionalString(value.detail, VISUAL_LIMITS.detailLength)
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
  const label = optionalString(value.label, VISUAL_LIMITS.labelLength)
  const marker = value.marker === 'bullet' || value.marker === 'check' || value.marker === 'rank' || value.marker === 'none'
    ? value.marker
    : 'bullet'
  if (label === null || !Array.isArray(value.items) || value.items.length === 0 || value.items.length > VISUAL_LIMITS.maxListItems) {
    return null
  }
  const items: VisualListItem[] = []
  for (const itemValue of value.items) {
    if (!isObject(itemValue) || !hasOnlyKeys(itemValue, ['label', 'detail', 'value', 'tone'])) {
      return null
    }
    const itemLabel = requiredString(itemValue.label, VISUAL_LIMITS.labelLength)
    const detail = optionalString(itemValue.detail, VISUAL_LIMITS.detailLength)
    const itemDisplayValue = optionalDisplayString(itemValue.value, VISUAL_LIMITS.labelLength)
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

function parseCallout(value: JsonObject): VisualCalloutNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'detail', 'tone'])) {
    return null
  }
  const label = requiredString(value.label, VISUAL_LIMITS.labelLength)
  const detail = requiredString(value.detail, VISUAL_LIMITS.detailLength)
  return label && detail ? {type: 'callout', label, detail, tone: parseTone(value.tone)} : null
}

function parseEvidence(value: JsonObject): VisualEvidenceNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'items'])) {
    return null
  }
  const label = optionalString(value.label, VISUAL_LIMITS.labelLength)
  if (label === null || !Array.isArray(value.items) || value.items.length === 0 || value.items.length > VISUAL_LIMITS.maxEvidenceItems) {
    return null
  }
  const items: VisualEvidenceItem[] = []
  for (const itemValue of value.items) {
    if (!isObject(itemValue) || !hasOnlyKeys(itemValue, ['basis', 'fact', 'interpretation', 'strength'])) {
      return null
    }
    const basis = requiredString(itemValue.basis, VISUAL_LIMITS.labelLength)
    const fact = requiredString(itemValue.fact, VISUAL_LIMITS.detailLength)
    const interpretation = optionalString(itemValue.interpretation, VISUAL_LIMITS.detailLength)
    const strength = parseEvidenceStrength(itemValue.strength)
    if (!basis || !fact || interpretation === null || !strength) {
      return null
    }
    items.push({basis, fact, ...(interpretation ? {interpretation} : {}), strength})
  }
  return {type: 'evidence', ...(label ? {label} : {}), items}
}

function parsePlot(value: JsonObject): VisualPlotNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'unit', 'mark', 'orientation', 'data', 'encoding', 'highlight'])) {
    return null
  }
  const label = optionalString(value.label, VISUAL_LIMITS.labelLength)
  const unit = optionalString(value.unit, VISUAL_LIMITS.fieldLength)
  const mark = value.mark === 'bar' || value.mark === 'line' ? value.mark : null
  const orientation = value.orientation === 'horizontal' || value.orientation === 'vertical'
    ? value.orientation
    : 'vertical'
  const data = parseData(value.data, VISUAL_LIMITS.maxPlotDataPoints)
  const encoding = parsePlotEncoding(value.encoding)
  const highlight = parseHighlight(value.highlight)
  if (label === null || unit === null || !mark || !data || !encoding || highlight === null) {
    return null
  }
  if (!validatePlotFields(data, encoding, highlight)) {
    return null
  }
  return {
    type: 'plot',
    ...(label ? {label} : {}),
    ...(unit ? {unit} : {}),
    mark,
    orientation,
    data,
    encoding,
    ...(highlight ? {highlight} : {}),
  }
}

function parsePlotEncoding(value: unknown): VisualPlotEncoding | null {
  if (!isObject(value) || !hasOnlyKeys(value, ['category', 'value', 'series', 'label'])) {
    return null
  }
  const category = parseEncodingChannel(value.category)
  const valueChannel = parseEncodingChannel(value.value)
  const series = value.series === undefined ? undefined : parseEncodingChannel(value.series)
  const label = value.label === undefined ? undefined : parseEncodingChannel(value.label)
  if (!category || !valueChannel || value.series !== undefined && !series || value.label !== undefined && !label) {
    return null
  }
  return {category, value: valueChannel, ...(series ? {series} : {}), ...(label ? {label} : {})}
}

function parseEncodingChannel(value: unknown): VisualEncodingChannel | null {
  if (!isObject(value) || !hasOnlyKeys(value, ['field', 'format'])) {
    return null
  }
  const field = requiredString(value.field, VISUAL_LIMITS.fieldLength)
  const format = parseFormat(value.format)
  if (!field || format === null) {
    return null
  }
  return {field, ...(format ? {format} : {})}
}

function parseHighlight(value: unknown): VisualHighlight | null | undefined {
  if (value === undefined) {
    return undefined
  }
  if (!isObject(value) || !hasOnlyKeys(value, ['field', 'equals'])) {
    return null
  }
  const field = requiredString(value.field, VISUAL_LIMITS.fieldLength)
  const equals = parseDataValue(value.equals)
  return field && equals !== null ? {field, equals} : null
}

function parseTable(value: JsonObject): VisualTableNode | null {
  if (!hasOnlyKeys(value, ['type', 'label', 'mode', 'columns', 'rows'])) {
    return null
  }
  const label = optionalString(value.label, VISUAL_LIMITS.labelLength)
  const mode = value.mode === 'plain' || value.mode === 'comparison' ? value.mode : 'plain'
  if (label === null || !Array.isArray(value.columns) || value.columns.length === 0 || value.columns.length > VISUAL_LIMITS.maxTableColumns) {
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
  if (!Array.isArray(value.rows) || value.rows.length === 0 || value.rows.length > VISUAL_LIMITS.maxTableRows) {
    return null
  }
  const rows: VisualTableRow[] = []
  const columnKeys = new Set(columns.map((column) => column.key))
  for (const rowValue of value.rows) {
    if (!isObject(rowValue) || !hasOnlyKeys(rowValue, ['id', 'values', 'tone', 'emphasis'])) {
      return null
    }
    const id = requiredString(rowValue.id, VISUAL_LIMITS.fieldLength)
    const values = parseDatum(rowValue.values)
    if (!id || !values || rows.some((row) => row.id === id) || Object.keys(values).some((key) => !columnKeys.has(key))) {
      return null
    }
    rows.push({id, values, tone: parseTone(rowValue.tone), emphasis: parseEmphasis(rowValue.emphasis)})
  }
  return {type: 'table', ...(label ? {label} : {}), mode, columns, rows}
}

function parseTableColumn(value: unknown): VisualTableColumn | null {
  if (!isObject(value) || !hasOnlyKeys(value, ['key', 'label', 'type', 'format'])) {
    return null
  }
  const key = requiredString(value.key, VISUAL_LIMITS.fieldLength)
  const label = requiredString(value.label, VISUAL_LIMITS.labelLength)
  const type = value.type === 'text' || value.type === 'number' || value.type === 'percent'
    || value.type === 'currency' || value.type === 'status' || value.type === 'bar'
    ? value.type
    : null
  const format = parseFormat(value.format)
  return key && label && type && format !== null
    ? {key, label, type, ...(format ? {format} : {})}
    : null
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
  if (entries.length === 0 || entries.length > VISUAL_LIMITS.maxPlotFields) {
    return null
  }
  const datum: VisualDatum = {}
  for (const [key, entryValue] of entries) {
    if (!requiredString(key, VISUAL_LIMITS.fieldLength)) {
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

function validatePlotFields(data: VisualDatum[], encoding: VisualPlotEncoding, highlight: VisualHighlight | undefined): boolean {
  const requiredFields = [encoding.category.field, encoding.value.field]
  if (encoding.series) {
    requiredFields.push(encoding.series.field)
  }
  if (encoding.label) {
    requiredFields.push(encoding.label.field)
  }
  if (highlight) {
    requiredFields.push(highlight.field)
  }
  return data.every((datum) => requiredFields.every((field) => datum[field] !== undefined)
    && typeof datum[encoding.value.field] === 'number')
}

function parseGap(value: unknown): VisualGap | null {
  if (value === undefined) {
    return 'normal'
  }
  return value === 'compact' || value === 'normal' || value === 'relaxed' ? value : null
}

function parseTone(value: unknown): VisualTone {
  return value === 'primary' || value === 'info' || value === 'success' || value === 'warning' || value === 'danger'
    ? value
    : 'neutral'
}

function parseEmphasis(value: unknown): VisualEmphasis {
  return value === 'strong' ? 'strong' : 'normal'
}

function parseEvidenceStrength(value: unknown): VisualEvidenceItem['strength'] | null {
  return value === 'strong' || value === 'moderate' || value === 'weak' || value === 'open'
    ? value
    : null
}

function parseFormat(value: unknown): VisualFormat | null | undefined {
  if (value === undefined) {
    return undefined
  }
  return value === 'number-0' || value === 'number-1' || value === 'percent-0' || value === 'percent-1'
    || value === 'compact-number' || value === 'currency-cny' || value === 'currency-usd'
    ? value
    : null
}

function parseDataValue(value: unknown): VisualDataValue | null {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null
  }
  return requiredString(value, VISUAL_LIMITS.detailLength)
}

function requiredString(value: unknown, maxLength: number): string | null {
  if (typeof value !== 'string') {
    return null
  }
  const normalized = value.trim()
  return normalized.length > 0 && normalized.length <= maxLength ? normalized : null
}

function optionalString(value: unknown, maxLength: number): string | null | undefined {
  return value === undefined ? undefined : requiredString(value, maxLength)
}

function displayString(value: unknown, maxLength: number): string | null {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? String(value) : null
  }
  return requiredString(value, maxLength)
}

function optionalDisplayString(value: unknown, maxLength: number): string | null | undefined {
  return value === undefined ? undefined : displayString(value, maxLength)
}

function hasOnlyKeys(value: JsonObject, allowedKeys: readonly string[]): boolean {
  const allowed = new Set(allowedKeys)
  return Object.keys(value).every((key) => allowed.has(key))
}

function isObject(value: unknown): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

type JsonObject = Record<string, unknown>
