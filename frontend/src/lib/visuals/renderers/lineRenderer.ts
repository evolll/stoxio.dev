import {axisBottom, axisLeft} from 'd3-axis'
import {pointer} from 'd3-selection'
import {buildLineGeometry, nearestLineCategory} from '../geometry/lineGeometry'
import {truncateLabel} from '../geometry/shared'
import type {LinePointGeometry, LineSeriesGeometry} from '../geometry/types'
import {formatLineReadout, formatPlotValue} from './format'
import {createPlotSvg, styleCategoryAxis, styleValueAxis} from './svg'
import {createPlotSeriesColor, PLOT_THEME} from './theme'
import type {PlotRenderContext} from './types'

export function renderLinePlot(context: PlotRenderContext): void {
  const {node, width, locale, onReadout} = context
  const geometry = buildLineGeometry(node, width)
  const svg = createPlotSvg(context.container, geometry.width, geometry.height, context.ariaLabel)
  const seriesColor = createPlotSeriesColor(node)
  const svgElement = svg.node()
  if (!svgElement) {
    return
  }

  const valueAxis = svg.append('g')
    .attr('transform', `translate(${geometry.plotLeft},0)`)
    .call(axisLeft(geometry.valueScale)
      .ticks(5)
      .tickSize(-(geometry.plotRight - geometry.plotLeft))
      .tickPadding(9))
  styleValueAxis(valueAxis)

  const categoryAxis = svg.append('g')
    .attr('transform', `translate(0,${geometry.plotBottom})`)
    .call(axisBottom(geometry.categoryScale)
      .tickSize(0)
      .tickPadding(12)
      .tickFormat((value) => truncateLabel(String(value), width < 480 ? 6 : 10)))
  styleCategoryAxis(categoryAxis)

  const focusLayer = svg.append('g').attr('display', 'none')
  focusLayer.append('rect')
    .attr('data-visual-focus-band', '')
    .attr('y', geometry.plotTop)
    .attr('width', 24)
    .attr('height', geometry.plotBottom - geometry.plotTop)
    .attr('fill', PLOT_THEME.focus)
    .attr('fill-opacity', 0.1)
  focusLayer.append('line')
    .attr('y1', geometry.plotTop)
    .attr('y2', geometry.plotBottom)
    .attr('stroke', PLOT_THEME.focus)
    .attr('stroke-opacity', 0.5)

  const seriesGroups = svg.append('g')
    .selectAll<SVGGElement, LineSeriesGeometry>('g')
    .data(geometry.series, (series) => series.key)
    .join('g')
    .style('color', (series) => seriesColor(series.label))

  seriesGroups.append('path')
    .attr('d', (series) => series.path)
    .attr('fill', 'none')
    .attr('stroke', 'currentColor')
    .attr('stroke-width', 2.5)

  const circles = seriesGroups
    .selectAll<SVGCircleElement, LinePointGeometry>('circle')
    .data((series) => series.points, (point) => point.key)
    .join('circle')
    .attr('cx', (point) => point.x)
    .attr('cy', (point) => point.y)
    .attr('r', 3.5)
    .attr('fill', (point) => point.highlighted ? PLOT_THEME.primary : PLOT_THEME.background)
    .attr('stroke', (point) => point.highlighted ? PLOT_THEME.primary : 'currentColor')
    .attr('stroke-width', 2)
    .attr('tabindex', 0)
    .attr('role', 'graphics-symbol')
    .style('outline', 'none')
    .style('transition', 'r 150ms ease')

  seriesGroups.each(function (series, seriesIndex) {
    const lastPoint = series.points[series.points.length - 1]
    if (!lastPoint) {
      return
    }
    const label = series.label ? `${series.label} ` : ''
    const group = seriesGroups.filter((candidate) => candidate.key === series.key)
    group.append('text')
      .attr('x', lastPoint.x + 10)
      .attr('y', lastPoint.y + 4 + seriesIndex * 2)
      .attr('fill', PLOT_THEME.foreground)
      .attr('font-family', 'inherit')
      .attr('font-size', 11)
      .attr('font-weight', 500)
      .style('font-variant-numeric', 'tabular-nums')
      .text(`${label}${formatPlotValue(node, lastPoint.value, locale)}`)
  })

  function activateCategory(category: string): void {
    const points = geometry.points.filter((point) => point.category === category)
    const x = points[0]?.x
    if (x === undefined) {
      return
    }
    focusLayer.attr('display', null)
    focusLayer.select('rect').attr('x', x - 12)
    focusLayer.select('line').attr('x1', x).attr('x2', x)
    circles.attr('r', (point) => point.category === category ? 5 : 3.5)
    onReadout(formatLineReadout(node, category, points, locale))
  }

  function clear(): void {
    focusLayer.attr('display', 'none')
    circles.attr('r', 3.5)
    onReadout(null)
  }

  circles
    .attr('aria-label', (point) => formatLineReadout(node, point.category, [point], locale))
    .on('focus', (_event, point) => activateCategory(point.category))
    .on('blur', clear)

  svg.append('rect')
    .attr('data-visual-line-hit', '')
    .attr('x', geometry.plotLeft)
    .attr('y', geometry.plotTop)
    .attr('width', geometry.plotRight - geometry.plotLeft)
    .attr('height', geometry.plotBottom - geometry.plotTop)
    .attr('fill', 'transparent')
    .style('cursor', 'crosshair')
    .style('pointer-events', 'all')
    .on('pointermove', (event) => {
      const [x] = pointer(event, svgElement)
      const category = nearestLineCategory(geometry, x)
      if (category) {
        activateCategory(category)
      }
    })
    .on('pointerleave', clear)
}
