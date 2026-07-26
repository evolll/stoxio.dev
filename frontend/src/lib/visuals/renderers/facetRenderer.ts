import {select} from 'd3-selection'
import {unique} from '../geometry/shared'
import type {VisualPlotNode} from '../types'
import {renderPlot} from './plotRenderer'
import {numberValue, valueDomain} from './plotHelpers'
import type {PlotRenderContext} from './types'

export function renderFacetPlot(context: PlotRenderContext): void {
  const {node} = context
  const facet = node.facet
  if (!facet) {
    return
  }
  const field = facet.field
  const keys = unique(node.data.map((datum) => String(datum[field])))
  const allValues = node.data.map((datum) => numberValue(datum, node.encoding.y.field))
  const sharedDomain = facet.shared ? valueDomain(node, allValues) : undefined
  const host = select(context.container)
    .append('div')
    .attr('data-visual-facet', '')
    .attr('class', 'grid min-w-0 grid-cols-1 gap-4 sm:grid-cols-2')

  for (const key of keys) {
    const panel = host.append('section')
      .attr('class', 'min-w-0')
    panel.append('h4')
      .attr('class', 'mb-1 text-xs font-medium text-muted-foreground')
      .text(key)
    const panelHost = panel.append('div').node()
    if (!panelHost) {
      continue
    }
    const panelNode: VisualPlotNode = {
      ...node,
      data: node.data.filter((datum) => String(datum[field]) === key),
      facet: undefined,
      ...(sharedDomain ? {domain: {value: sharedDomain}} : {}),
    }
    renderPlot({
      ...context,
      container: panelHost,
      node: panelNode,
      width: Math.max(300, Math.floor(context.width / 2 - 12)),
      ariaLabel: `${context.ariaLabel} · ${key}`,
      onReadout: (value) => context.onReadout(value ? `${key} · ${value}` : null),
    })
  }
}
