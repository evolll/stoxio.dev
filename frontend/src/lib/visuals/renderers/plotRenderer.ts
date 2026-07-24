import {renderBarPlot} from './barRenderer'
import {renderLinePlot} from './lineRenderer'
import {clearPlot} from './svg'
import type {PlotRenderContext} from './types'

type PlotRenderer = (context: PlotRenderContext) => void

const PLOT_RENDERERS: Record<PlotRenderContext['node']['mark'], PlotRenderer> = {
  bar: renderBarPlot,
  line: renderLinePlot,
}

export function renderPlot(context: PlotRenderContext): void {
  clearPlot(context.container)
  PLOT_RENDERERS[context.node.mark](context)
}

export {clearPlot}
