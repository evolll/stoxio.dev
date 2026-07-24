import type {VisualPlotNode} from '../types'

export interface PlotRenderContext {
  container: HTMLElement
  node: VisualPlotNode
  width: number
  locale: string
  ariaLabel: string
  onReadout: (readout: string | null) => void
}
