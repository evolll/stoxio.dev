import {select} from 'd3-selection'
import type {VisualPlotNode} from '../types'

interface PlotLegendItem {
  key: string
  label: string
}

interface PlotLegendOptions {
  container: HTMLElement
  node: VisualPlotNode
  backgroundClass: (series: string) => string
  onActivate: (series: string) => void
  onClear: () => void
  items?: PlotLegendItem[]
  swatchMode?: 'line' | 'square'
}

export function renderPlotLegend(options: PlotLegendOptions): void {
  const items = options.items ?? buildLegendItems(options.node)
  const legend = select(options.container)
    .insert('div', 'svg')
    .attr('data-visual-legend', '')
    .attr('role', 'list')
    .attr('class', 'flex min-h-6 flex-wrap items-center gap-x-3 gap-y-1 pt-0.5 pb-1')

  const itemSelection = legend
    .selectAll<HTMLSpanElement, PlotLegendItem>('span')
    .data(items, (item) => item.key)
    .join('span')
    .attr('role', 'listitem')
    .attr('tabindex', 0)
    .attr('class', legendItemClass(false))

  itemSelection.append('span')
    .attr('aria-hidden', 'true')
    .attr('class', (item) => [
      'inline-block shrink-0',
      (options.swatchMode ?? legendSwatchMode(options.node.mark)) === 'line'
        ? 'h-[3px] w-4 rounded-full'
        : 'size-2.5 rounded-sm',
      options.backgroundClass(item.key),
    ].join(' '))

  itemSelection.append('span').text((item) => item.label)

  function activate(item: PlotLegendItem): void {
    itemSelection.attr('class', (candidate) => legendItemClass(candidate.key === item.key))
    options.onActivate(item.key)
  }

  function clear(): void {
    itemSelection.attr('class', legendItemClass(false))
    options.onClear()
  }

  itemSelection
    .on('pointerenter', (_event, item) => activate(item))
    .on('pointerleave', clear)
    .on('focus', (_event, item) => activate(item))
    .on('blur', clear)
}

function legendSwatchMode(mark: VisualPlotNode['mark']): 'line' | 'square' {
  return mark === 'line' || mark === 'area' || mark === 'band-line' || mark === 'slope'
    ? 'line'
    : 'square'
}

function legendItemClass(active: boolean): string {
  const stateClass = active ? 'bg-muted text-foreground' : 'text-muted-foreground'
  return `inline-flex items-center gap-1.5 rounded-md px-1.5 py-1 text-xs leading-tight transition-colors motion-reduce:transition-none ${stateClass}`
}

function buildLegendItems(node: VisualPlotNode): PlotLegendItem[] {
  const seriesField = node.encoding.series?.field
  if (!seriesField) {
    return [{key: '', label: node.label ?? node.encoding.y.label ?? node.encoding.y.field}]
  }
  return Array.from(new Set(node.data.map((datum) => String(datum[seriesField]))))
    .map((series) => ({key: series, label: series}))
}
