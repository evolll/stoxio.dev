import {extent} from 'd3-array'
import {scaleLinear, scaleLog, scalePoint} from 'd3-scale'
import {line} from 'd3-shape'
import type {VisualPlotNode} from '../types'
import {annotationValues, lineMargin, pointAnnotation, PLOT_HEIGHT, PLOT_WIDTH, unique} from './shared'
import type {LineGeometry, LinePointGeometry} from './types'

export function buildLineGeometry(node: VisualPlotNode, width = PLOT_WIDTH): LineGeometry {
  const margin = lineMargin(width)
  const plotRight = width - margin.right
  const plotBottom = PLOT_HEIGHT - margin.bottom
  const categoryField = node.encoding.x.field
  const valueField = node.encoding.y.field
  const seriesField = node.encoding.series?.field
  const categories = unique(node.data.map((datum) => String(datum[categoryField])))
  const categoryIsNumeric = node.data.every((datum) => typeof datum[categoryField] === 'number'
    && Number.isFinite(datum[categoryField]))
  const seriesValues = unique(node.data.map((datum) => seriesField ? String(datum[seriesField]) : ''))
  const values = [
    ...node.data.map((datum) => datum[valueField] as number),
    ...annotationValues(node),
  ]
  const domainValues = node.scale === 'log' ? values.filter((value) => value > 0) : values
  const [minimum = node.scale === 'log' ? 1 : 0, maximum = node.scale === 'log' ? 10 : 1] = node.domain?.value ?? extent(domainValues)
  const span = Math.max(Math.abs(maximum - minimum), Math.abs(maximum) * 0.05, 1)
  const valueScale = node.scale === 'log'
    ? scaleLog([minimum / Math.pow(10, 0.12), maximum * Math.pow(10, 0.12)], [plotBottom, margin.top]).nice()
    : scaleLinear([minimum - span * 0.12, maximum + span * 0.12], [plotBottom, margin.top]).nice()
  const numericCategories = categoryIsNumeric
    ? node.data.map((datum) => datum[categoryField] as number)
    : []
  const categoryScale = categoryIsNumeric
    ? scaleLinear(numericDomain(numericCategories), [margin.left, plotRight]).nice()
    : scalePoint(categories, [margin.left, plotRight]).padding(0.35)
  const categoryPosition = (category: string): number | undefined => {
    if (!categoryIsNumeric) {
      return (categoryScale as ReturnType<typeof scalePoint<string>>)(category)
    }
    const numericCategory = Number(category)
    return Number.isFinite(numericCategory)
      ? (categoryScale as ReturnType<typeof scaleLinear<number, number>>)(numericCategory)
      : undefined
  }
  const pathGenerator = line<LinePointGeometry>()
    .x((point) => point.x)
    .y((point) => point.y)
  const points: LinePointGeometry[] = []
  const series = seriesValues.map((seriesValue) => {
    const matchingData = node.data.filter((datum) => (seriesField ? String(datum[seriesField]) : '') === seriesValue)
    if (categoryIsNumeric) {
      matchingData.sort((left, right) => Number(left[categoryField]) - Number(right[categoryField]))
    }
    const seriesPoints = matchingData.map((datum, index) => {
      const category = String(datum[categoryField])
      const point = {
        key: `${category}:${seriesValue}:${index}`,
        category,
        series: seriesValue,
        value: datum[valueField] as number,
        datum,
        annotation: pointAnnotation(node, datum),
        x: categoryPosition(category) ?? margin.left,
        y: valueScale(datum[valueField] as number),
      }
      points.push(point)
      return point
    })
    return {
      key: seriesValue || 'value',
      label: seriesValue,
      path: pathGenerator(seriesPoints) ?? '',
      points: seriesPoints,
    }
  })
  return {
    width,
    height: PLOT_HEIGHT,
    plotLeft: margin.left,
    plotRight,
    plotTop: margin.top,
    plotBottom,
    categoryScale,
    categoryPosition,
    categoryIsNumeric,
    valueScale,
    series,
    points,
  }
}

function numericDomain(values: number[]): [number, number] {
  const minimum = Math.min(...values)
  const maximum = Math.max(...values)
  if (minimum === maximum) {
    return [minimum - 1, maximum + 1]
  }
  return [minimum, maximum]
}

export function nearestLineCategory(geometry: LineGeometry, x: number): string | null {
  let nearest: LinePointGeometry | null = null
  let distance = Number.POSITIVE_INFINITY
  for (const point of geometry.points) {
    const candidateDistance = Math.abs(point.x - x)
    if (candidateDistance < distance) {
      distance = candidateDistance
      nearest = point
    }
  }
  return nearest?.category ?? null
}
