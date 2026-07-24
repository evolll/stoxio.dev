import {axisBottom, axisLeft, axisTop} from 'd3-axis'
import {buildBarGeometry} from '../geometry/barGeometry'
import {truncateLabel} from '../geometry/shared'
import type {BarMarkGeometry} from '../geometry/types'
import {formatBarLabel, formatMarkReadout} from './format'
import {createPlotSvg, styleCategoryAxis, styleValueAxis} from './svg'
import {createPlotSeriesColor, PLOT_THEME} from './theme'
import type {PlotRenderContext} from './types'

export function renderBarPlot(context: PlotRenderContext): void {
  const {node, width, locale, onReadout} = context
  const geometry = buildBarGeometry(node, width)
  const svg = createPlotSvg(context.container, geometry.width, geometry.height, context.ariaLabel)
  const seriesColor = createPlotSeriesColor(node)

  if (geometry.orientation === 'horizontal') {
    const valueAxis = svg.append('g')
      .attr('transform', `translate(0,${geometry.plotTop})`)
      .call(axisTop(geometry.valueScale)
        .ticks(5)
        .tickSize(-(geometry.plotBottom - geometry.plotTop))
        .tickPadding(8))
    styleValueAxis(valueAxis)

    const categoryAxis = svg.append('g')
      .attr('transform', `translate(${geometry.plotLeft},0)`)
      .call(axisLeft(geometry.categoryScale)
        .tickSize(0)
        .tickPadding(10)
        .tickFormat((value) => truncateLabel(String(value), width < 480 ? 7 : 16)))
    styleCategoryAxis(categoryAxis)
  } else {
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
  }

  const marks = svg.append('g')
    .selectAll<SVGGElement, BarMarkGeometry>('g')
    .data(geometry.marks, (mark) => mark.key)
    .join('g')
    .attr('tabindex', 0)
    .attr('role', 'graphics-symbol')
    .attr('aria-label', (mark) => formatMarkReadout(node, mark, locale))
    .style('color', (mark) => mark.highlighted ? PLOT_THEME.primary : seriesColor(mark.series))
    .style('outline', 'none')
    .style('transition', 'opacity 150ms ease')

  const hitAreas = marks.append('rect')
    .attr('data-visual-bar-hit', '')
    .attr('x', (mark) => mark.hitX)
    .attr('y', (mark) => mark.hitY)
    .attr('width', (mark) => mark.hitWidth)
    .attr('height', (mark) => mark.hitHeight)
    .attr('fill', 'transparent')
    .style('pointer-events', 'all')

  marks.append('rect')
    .attr('x', (mark) => mark.x)
    .attr('y', (mark) => mark.y)
    .attr('width', (mark) => mark.width)
    .attr('height', (mark) => mark.height)
    .attr('rx', 3)
    .attr('fill', 'currentColor')
    .style('pointer-events', 'none')

  marks.append('text')
    .attr('x', (mark) => geometry.orientation === 'horizontal' ? mark.x + mark.width + 8 : mark.x + mark.width / 2)
    .attr('y', (mark) => geometry.orientation === 'horizontal' ? mark.y + mark.height / 2 + 4 : mark.y - 8)
    .attr('text-anchor', geometry.orientation === 'horizontal' ? 'start' : 'middle')
    .attr('fill', PLOT_THEME.foreground)
    .attr('font-family', 'inherit')
    .attr('font-size', 11)
    .attr('font-weight', 500)
    .style('font-variant-numeric', 'tabular-nums')
    .style('pointer-events', 'none')
    .text((mark) => formatBarLabel(node, mark, locale))

  function activate(mark: BarMarkGeometry): void {
    marks.style('opacity', (candidate) => candidate.key === mark.key ? 1 : 0.3)
    hitAreas
      .attr('fill', (candidate) => candidate.key === mark.key ? PLOT_THEME.muted : 'transparent')
      .attr('fill-opacity', (candidate) => candidate.key === mark.key ? 0.45 : 0)
    onReadout(formatMarkReadout(node, mark, locale))
  }

  function clear(): void {
    marks.style('opacity', 1)
    hitAreas.attr('fill', 'transparent').attr('fill-opacity', 0)
    onReadout(null)
  }

  marks
    .on('pointerenter', (_event, mark) => activate(mark))
    .on('pointerleave', clear)
    .on('focus', (_event, mark) => activate(mark))
    .on('blur', clear)
}
