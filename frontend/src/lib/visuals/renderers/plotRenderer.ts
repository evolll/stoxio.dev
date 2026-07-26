import {renderBarPlot} from './barRenderer'
import {renderLinePlot} from './lineRenderer'
import {renderArea} from './areaRenderer'
import {renderBandLine} from './bandLineRenderer'
import {renderHeatmap} from './heatmapRenderer'
import {renderPie} from './pieRenderer'
import {renderRadar} from './radarRenderer'
import {renderStackedBar} from './stackedBarRenderer'
import {renderScatter} from './scatterRenderer'
import {renderQuadrant} from './quadrantRenderer'
import {renderBox} from './boxRenderer'
import {renderBullet} from './bulletRenderer'
import {renderDumbbell} from './dumbbellRenderer'
import {renderFunnel} from './funnelRenderer'
import {renderHistogram} from './histogramRenderer'
import {renderLollipop} from './lollipopRenderer'
import {renderRangeBar} from './rangeBarRenderer'
import {renderWaterfall} from './waterfallRenderer'
import {renderFacetPlot} from './facetRenderer'
import {renderLayeredPlot} from './layeredRenderer'
import {clearPlot} from './svg'
import type {VisualPlotMark} from '../types'
import type {PlotRenderContext} from './types'

export type PlotRenderer = (context: PlotRenderContext) => void

export const PLOT_RENDERERS: Readonly<Record<VisualPlotMark, PlotRenderer>> = {
  bar: renderBarPlot,
  'stacked-bar': renderStackedBar,
  line: renderLinePlot,
  area: renderArea,
  'band-line': renderBandLine,
  scatter: renderScatter,
  bubble: renderScatter,
  quadrant: renderQuadrant,
  pie: renderPie,
  donut: renderPie,
  heatmap: renderHeatmap,
  radar: renderRadar,
  histogram: renderHistogram,
  'range-bar': renderRangeBar,
  dumbbell: renderDumbbell,
  slope: renderDumbbell,
  lollipop: renderLollipop,
  bullet: renderBullet,
  waterfall: renderWaterfall,
  box: renderBox,
  funnel: renderFunnel,
}

export function renderPlot(context: PlotRenderContext): void {
  clearPlot(context.container)
  if (context.node.facet) {
    renderFacetPlot(context)
    return
  }
  if (context.node.layers && context.node.layers.length > 0) {
    renderLayeredPlot(context)
    return
  }
  PLOT_RENDERERS[context.node.mark](context)
}

export {clearPlot}
