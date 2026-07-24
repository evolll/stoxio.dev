import {extent} from 'd3-array'
import {scaleLinear, scalePoint} from 'd3-scale'
import {line} from 'd3-shape'
import type {VisualPlotNode} from '../types'
import {isHighlighted, lineMargin, PLOT_HEIGHT, PLOT_WIDTH, unique} from './shared'
import type {LineGeometry, LinePointGeometry} from './types'

export function buildLineGeometry(node: VisualPlotNode, width = PLOT_WIDTH): LineGeometry {
  const margin = lineMargin(width)
  const plotRight = width - margin.right
  const plotBottom = PLOT_HEIGHT - margin.bottom
  const categoryField = node.encoding.category.field
  const valueField = node.encoding.value.field
  const seriesField = node.encoding.series?.field
  const categories = unique(node.data.map((datum) => String(datum[categoryField])))
  const seriesValues = unique(node.data.map((datum) => seriesField ? String(datum[seriesField]) : ''))
  const values = node.data.map((datum) => datum[valueField] as number)
  const [minimum = 0, maximum = 1] = extent(values)
  const span = Math.max(Math.abs(maximum - minimum), Math.abs(maximum) * 0.05, 1)
  const valueScale = scaleLinear([minimum - span * 0.12, maximum + span * 0.12], [plotBottom, margin.top]).nice()
  const categoryScale = scalePoint(categories, [margin.left, plotRight]).padding(0.35)
  const pathGenerator = line<LinePointGeometry>()
    .x((point) => point.x)
    .y((point) => point.y)
  const points: LinePointGeometry[] = []
  const series = seriesValues.map((seriesValue) => {
    const matchingData = node.data.filter((datum) => (seriesField ? String(datum[seriesField]) : '') === seriesValue)
    const seriesPoints = matchingData.map((datum, index) => {
      const category = String(datum[categoryField])
      const point = {
        key: `${category}:${seriesValue}:${index}`,
        category,
        series: seriesValue,
        value: datum[valueField] as number,
        datum,
        highlighted: isHighlighted(node, datum),
        x: categoryScale(category) ?? margin.left,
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
    valueScale,
    series,
    points,
  }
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
