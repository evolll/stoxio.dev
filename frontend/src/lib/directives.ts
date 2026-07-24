import type {ChatDirective, DiagramEdge, DiagramNode, DiagramTag, StepItem, TimelineItem} from './types'
import {parseVisualDirective} from './visuals/parser'

/**
 * A parsed segment of an assistant message: either a run of markdown prose, or an inline directive
 * widget that was embedded in the text via a directive fenced block.
 */
export type MessageSegment =
  | { kind: 'markdown'; text: string }
  | { kind: 'directive'; directive: ChatDirective }

interface DirectiveFence {
  start: number
  end: number
  body: string
  source: string
}

/**
 * Splits an assistant message into ordered markdown / directive segments so each embedded widget
 * renders exactly where the model placed it.
 *
 * Streaming-safe: a trailing directive fence that has not been closed yet is withheld, so a
 * half-arrived JSON block is never shown as raw text or parsed early.
 */
export function parseMessageSegments(text: string): MessageSegment[] {
  if (!text) {
    return []
  }
  const segments: MessageSegment[] = []
  let cursor = 0
  let next = nextFence(text, cursor)
  while (next) {
    pushMarkdown(segments, text.slice(cursor, next.start))
    const directive = parseDirective(next.body)
    if (directive) {
      segments.push({kind: 'directive', directive})
    } else {
      pushMarkdown(segments, next.source)
    }
    cursor = next.end
    next = nextFence(text, cursor)
  }
  pushMarkdown(segments, closedTail(text, cursor))
  return segments
}

function nextFence(text: string, from: number): DirectiveFence | null {
  const openingStart = text.indexOf(DIRECTIVE_OPENER, from)
  if (openingStart < 0) {
    return null
  }
  const bodyStart = text.indexOf('\n', openingStart)
  if (bodyStart < 0) {
    return null
  }
  const closingStart = closingFenceIndex(text, bodyStart + 1)
  if (closingStart < 0) {
    return null
  }
  const closingEnd = closingStart + FENCE_CLOSING.length
  return {
    start: openingStart,
    end: closingEnd,
    body: text.slice(bodyStart + 1, closingStart),
    source: text.slice(openingStart, closingEnd),
  }
}

function closingFenceIndex(text: string, from: number): number {
  let cursor = from
  while (cursor < text.length) {
    const lineEnd = text.indexOf('\n', cursor)
    const end = lineEnd < 0 ? text.length : lineEnd
    if (text.slice(cursor, end).trim() === FENCE_CLOSING) {
      return cursor
    }
    if (lineEnd < 0) {
      return -1
    }
    cursor = lineEnd + 1
  }
  return -1
}

function closedTail(text: string, from: number): string {
  const tail = text.slice(from)
  const openIndex = tail.indexOf(DIRECTIVE_OPENER)
  if (openIndex < 0) {
    return tail
  }
  return tail.slice(0, openIndex)
}

function pushMarkdown(segments: MessageSegment[], text: string): void {
  if (text.trim().length === 0) {
    return
  }
  segments.push({kind: 'markdown', text})
}

function parseDirective(body: string): ChatDirective | null {
  const value = parseJsonObject(body)
  if (!value) {
    return null
  }
  const type = stringField(value, 'type')
  switch (type) {
    case 'chart':
      return chartDirective(value)
    case 'instrument':
      return instrumentDirective(value)
    case 'portfolio':
      return {type: 'portfolio'}
    case 'calendar':
      return calendarDirective(value)
    case 'compare':
      return compareDirective(value)
    case 'timeline':
      return timelineDirective(value)
    case 'steps':
      return stepsDirective(value)
    case 'diagram':
      return diagramDirective(value)
    case 'visual':
      return parseVisualDirective(value)
    default:
      return null
  }
}

function chartDirective(value: JsonObject): ChatDirective | null {
  const instrumentId = stringField(value, 'instrumentId')
  if (!instrumentId) {
    return null
  }
  return {
    type: 'chart',
    instrumentId,
    period: optionalStringField(value, 'period'),
  }
}

function instrumentDirective(value: JsonObject): ChatDirective | null {
  const instrumentId = stringField(value, 'instrumentId')
  if (!instrumentId) {
    return null
  }
  return {
    type: 'instrument',
    instrumentId,
  }
}

function calendarDirective(value: JsonObject): ChatDirective | null {
  const instrumentId = stringField(value, 'instrumentId')
  if (!instrumentId) {
    return null
  }
  return {
    type: 'calendar',
    instrumentId,
  }
}

function compareDirective(value: JsonObject): ChatDirective | null {
  const instrumentIds = stringArrayField(value, 'instrumentIds')
  if (instrumentIds.length === 0) {
    return null
  }
  return {
    type: 'compare',
    instrumentIds,
    period: optionalStringField(value, 'period'),
  }
}

function timelineDirective(value: JsonObject): ChatDirective {
  return {
    type: 'timeline',
    items: objectArrayField(value, 'items')
      .map(timelineItem)
      .filter((item): item is TimelineItem => item !== null),
  }
}

function timelineItem(value: JsonObject): TimelineItem | null {
  const time = stringField(value, 'time')
  const title = stringField(value, 'title')
  if (!time || !title) {
    return null
  }
  return {
    time,
    title,
    detail: optionalStringField(value, 'detail'),
    tag: optionalStringField(value, 'tag'),
    link: optionalStringField(value, 'link'),
  }
}

function stepsDirective(value: JsonObject): ChatDirective {
  return {
    type: 'steps',
    current: numberField(value, 'current'),
    items: objectArrayField(value, 'items')
      .map(stepItem)
      .filter((item): item is StepItem => item !== null),
  }
}

function stepItem(value: JsonObject): StepItem | null {
  const title = stringField(value, 'title')
  if (!title) {
    return null
  }
  return {
    title,
    detail: optionalStringField(value, 'detail'),
    status: stepStatusField(value, 'status'),
  }
}

function diagramDirective(value: JsonObject): ChatDirective {
  return {
    type: 'diagram',
    title: optionalStringField(value, 'title'),
    nodes: objectArrayField(value, 'nodes')
      .map(diagramNode)
      .filter((node): node is DiagramNode => node !== null),
    edges: objectArrayField(value, 'edges')
      .map(diagramEdge)
      .filter((edge): edge is DiagramEdge => edge !== null),
  }
}

function diagramNode(value: JsonObject): DiagramNode | null {
  const id = stringField(value, 'id')
  const label = stringField(value, 'label')
  if (!id || !label) {
    return null
  }
  return {
    id,
    label,
    detail: optionalStringField(value, 'detail'),
    tag: diagramTagField(value, 'tag'),
  }
}

function diagramEdge(value: JsonObject): DiagramEdge | null {
  const from = stringField(value, 'from')
  const to = stringField(value, 'to')
  if (!from || !to) {
    return null
  }
  return {
    from,
    to,
    label: optionalStringField(value, 'label'),
  }
}

function parseJsonObject(body: string): JsonObject | null {
  const trimmed = body.trim()
  if (!trimmed.startsWith('{')) {
    return null
  }
  try {
    const parsed = JSON.parse(trimmed) as JsonValue
    return isJsonObject(parsed) ? parsed : null
  } catch {
    return null
  }
}

function objectArrayField(value: JsonObject, field: string): JsonObject[] {
  const fieldValue = value[field]
  return Array.isArray(fieldValue) ? fieldValue.filter(isJsonObject) : []
}

function stringArrayField(value: JsonObject, field: string): string[] {
  const fieldValue = value[field]
  return Array.isArray(fieldValue) ? fieldValue.filter(isNonEmptyString) : []
}

function stringField(value: JsonObject, field: string): string | null {
  const fieldValue = value[field]
  return isNonEmptyString(fieldValue) ? fieldValue : null
}

function optionalStringField(value: JsonObject, field: string): string | undefined {
  return stringField(value, field) ?? undefined
}

function numberField(value: JsonObject, field: string): number | undefined {
  const fieldValue = value[field]
  return typeof fieldValue === 'number' && Number.isFinite(fieldValue) ? fieldValue : undefined
}

function stepStatusField(value: JsonObject, field: string): StepItem['status'] {
  const fieldValue = value[field]
  return fieldValue === 'done' || fieldValue === 'active' || fieldValue === 'pending'
    ? fieldValue
    : undefined
}

function diagramTagField(value: JsonObject, field: string): DiagramTag | undefined {
  const fieldValue = value[field]
  return fieldValue === 'primary'
    || fieldValue === 'secondary'
    || fieldValue === 'info'
    || fieldValue === 'success'
    || fieldValue === 'warning'
    || fieldValue === 'danger'
    ? fieldValue
    : undefined
}

function isJsonObject(value: JsonValue | undefined): value is JsonObject {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

function isNonEmptyString(value: JsonValue | undefined): value is string {
  return typeof value === 'string' && value.length > 0
}

type JsonObject = {
  readonly [key: string]: JsonValue | undefined
}

type JsonValue =
  | string
  | number
  | boolean
  | null
  | JsonObject
  | JsonValue[]

const DIRECTIVE_OPENER = '```directive'
const FENCE_CLOSING = '```'
