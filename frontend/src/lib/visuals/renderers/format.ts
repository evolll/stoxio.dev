import {formatVisualValue} from '../formats'
import type {BarMarkGeometry, LinePointGeometry} from '../geometry/types'
import type {VisualPlotNode} from '../types'

export function formatPlotValue(node: VisualPlotNode, value: number, locale: string): string {
  const format = node.encoding.y.format ?? (node.unit === '%' ? 'percent' : undefined)
  const formatted = formatVisualValue(value, format, locale, node.encoding.y.currency)
  const includesUnit = format === 'percent' || format === 'currency'
  return node.unit && !includesUnit ? `${formatted} ${node.unit}` : formatted
}

export function formatMarkReadout(
  node: VisualPlotNode,
  mark: BarMarkGeometry | LinePointGeometry,
  locale: string,
): string {
  const series = mark.series ? ` · ${mark.series}` : ''
  return `${mark.category}${series} · ${formatPlotValue(node, mark.value, locale)}`
}

export function formatBarLabel(
  node: VisualPlotNode,
  mark: BarMarkGeometry,
  locale: string,
): string {
  const labelChannel = node.encoding.label
  if (!labelChannel) {
    return formatPlotValue(node, mark.value, locale)
  }
  return formatVisualValue(mark.datum[labelChannel.field], labelChannel.format, locale, labelChannel.currency)
}

export function formatLineReadout(
  node: VisualPlotNode,
  category: string,
  points: LinePointGeometry[],
  locale: string,
): string {
  const values = points.map((point) => {
    const series = point.series ? `${point.series} ` : ''
    return `${series}${formatPlotValue(node, point.value, locale)}`
  }).join(' · ')
  return `${category} · ${values}`
}
